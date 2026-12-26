package com.hsr.railfocus.domain.service

import android.os.SystemClock
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.model.Station
import com.hsr.railfocus.domain.model.WeatherInfo
import com.hsr.railfocus.data.repository.WeatherRepository
import com.hsr.railfocus.domain.model.journey.JourneyProgress
import com.hsr.railfocus.domain.model.journey.JourneyProgressTracker
import com.hsr.railfocus.domain.model.journey.StationArrivalDetector
import com.hsr.railfocus.domain.model.journey.TrainSpeedModel
import com.hsr.railfocus.util.GeoPoint
import com.hsr.railfocus.util.TrackPolyline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 旅程计时服务
 * 
 * 增强版：集成进度追踪、速度模型、到站检测与「Just Go」开放式漫游模式。
 * 基于 timeProvider() 进行绝对时间测量，
 * 确保在锁屏休眠（Doze mode）期间时间流逝不受主线程挂起影响。
 */
@Singleton
class JourneyTimerService @Inject constructor(
    private val progressTracker: JourneyProgressTracker,
    private val arrivalDetector: StationArrivalDetector,
    private val cityTransitionTracker: CityTransitionTracker? = null,
    private val weatherRepository: WeatherRepository? = null,
    private val weatherManager: WeatherManager? = null,
    private val justGoRoutePlanner: JustGoRoutePlanner? = null,
) {

    sealed class TimerState {
        data object Idle : TimerState()
        data class Running(
            val remainingSeconds: Int,
            val totalSeconds: Int,
            val elapsedSeconds: Int = (totalSeconds - remainingSeconds).coerceAtLeast(0),
            val isOpenEnded: Boolean = false,
        ) : TimerState()
        data object Paused : TimerState()
        data object Completed : TimerState()
    }

    data class OpenEndedCompletionResult(
        val endStation: Station,
        val completedPath: PathResult,
        val completedSegments: List<List<GeoPoint>>,
        val elapsedSeconds: Int,
        val delayMinutes: Int,
    )

    private var timerJob: Job? = null
    private var weatherCheckJob: Job? = null
    
    // 计时器状态
    private val _state = MutableStateFlow<TimerState>(TimerState.Idle)
    val state: StateFlow<TimerState> = _state.asStateFlow()

    // 旅程进度（包含位置、速度等）
    private val _progress = MutableStateFlow<JourneyProgress?>(null)
    val progress: StateFlow<JourneyProgress?> = _progress.asStateFlow()

    // 当前实时路径（常规模式固定，Just Go 模式随站扩展）
    private val _livePath = MutableStateFlow<PathResult?>(null)
    val livePath: StateFlow<PathResult?> = _livePath.asStateFlow()

    // 当前实时区段真实铁路折线（与 livePath 同步增长）
    private val _liveSegmentGeometries = MutableStateFlow<List<List<GeoPoint>>>(emptyList())
    val liveSegmentGeometries: StateFlow<List<List<GeoPoint>>> = _liveSegmentGeometries.asStateFlow()

    // Just Go 模式已抵达的车站（不含出发站），到达至少一站即可随时下车完成
    private val _reachedStations = MutableStateFlow<List<Station>>(emptyList())
    val reachedStations: StateFlow<List<Station>> = _reachedStations.asStateFlow()
    
    // 站点到达事件
    private val _stationArrival = MutableSharedFlow<Station>()
    val stationArrival: SharedFlow<Station> = _stationArrival.asSharedFlow()
    
    // 站点发车事件（停靠结束、驶离站台）
    private val _stationDeparture = MutableSharedFlow<Station>()
    val stationDeparture: SharedFlow<Station> = _stationDeparture.asSharedFlow()

    // 即将到达事件（提前触发动画）
    private val _upcomingArrival = MutableSharedFlow<Station>()
    val upcomingArrival: SharedFlow<Station> = _upcomingArrival.asSharedFlow()

    // 跨城事件（当列车跨越网格并进入另一个地级市时触发）
    private val _cityTransition = MutableSharedFlow<CityTransitionTracker.CityTransition>()
    val cityTransition: SharedFlow<CityTransitionTracker.CityTransition> = _cityTransition.asSharedFlow()

    // 当前列车位置的天气（后台随旅程行进持续刷新）
    val currentWeather: StateFlow<WeatherInfo?> =
        cityTransitionTracker?.currentWeatherFlow ?: MutableStateFlow(null)

    private var savedRemainingSeconds: Int = 0
    private var totalSessionSeconds: Int = 0
    private var currentPath: PathResult? = null
    private var currentSegmentTracks: List<TrackPolyline> = emptyList()

    // Just Go 开放式漫游状态
    private var openEndedMode: Boolean = false
    private var openEndedSavedElapsedSeconds: Int = 0
    private val openEndedSpeedModel = TrainSpeedModel()
    private val openEndedStations = mutableListOf<Station>()
    private val openEndedEdges = mutableListOf<PathResult.PathEdge>()
    private val openEndedGeometries = mutableListOf<List<GeoPoint>>()
    private val openEndedLegDurationsSec = mutableListOf<Int>()
    private val openEndedDwellDurationsSec = mutableListOf<Int>()
    private var openEndedHistoricalVisited: Set<String> = emptySet()
    private val openEndedSessionVisited = LinkedHashSet<String>()
    private var openEndedEmittedArrivalCount: Int = 0
    private var openEndedEmittedDepartureCount: Int = 0
    private var openEndedNeedsVisitedLoad: Boolean = false

    val isOpenEnded: Boolean
        get() = openEndedMode

    // 时间源函数，默认使用 timeProvider() 包含休眠时间，单元测试可注入
    var timeProvider: () -> Long = { SystemClock.elapsedRealtime() }

    private var startRealtimeMillis: Long = 0L
    private var pauseStartRealtimeMillis: Long = 0L
    private var totalPauseRealtimeMillis: Long = 0L

    /** 当前旅程累计晚点秒数（暂停时间） */
    val delaySeconds: Int
        get() {
            val currentPause = if (_state.value is TimerState.Paused && pauseStartRealtimeMillis > 0L) {
                timeProvider() - pauseStartRealtimeMillis
            } else 0L
            return ((totalPauseRealtimeMillis + currentPause) / 1000L).toInt()
        }

    /** 当前旅程累计晚点分钟数 */
    val delayMinutes: Int
        get() = (delaySeconds + 59) / 60

    /**
     * 启动计时器（基础版本，无进度追踪）
     */
    fun start(durationSeconds: Int, scope: CoroutineScope) {
        startBasic(remainingSeconds = durationSeconds, totalSeconds = durationSeconds, scope = scope)
    }

    /**
     * 启动基础计时器，可分别指定剩余时间与总时间，
     * 以便暂停恢复后保持原始的进度百分比。
     */
    private fun startBasic(remainingSeconds: Int, totalSeconds: Int, scope: CoroutineScope) {
        timerJob?.cancel()
        resetOpenEndedInternal()
        totalSessionSeconds = totalSeconds
        savedRemainingSeconds = remainingSeconds
        val elapsedSeconds = (totalSeconds - remainingSeconds).coerceAtLeast(0)
        startRealtimeMillis = timeProvider() - (elapsedSeconds * 1000L)
        pauseStartRealtimeMillis = 0L
        totalPauseRealtimeMillis = 0L

        _state.value = TimerState.Running(remainingSeconds, totalSeconds)
        _progress.value = null
        currentPath = null
        _livePath.value = null
        _liveSegmentGeometries.value = emptyList()
        currentSegmentTracks = emptyList()

        timerJob = scope.launch {
            while (isActive) {
                val now = timeProvider()
                val realElapsed = ((now - startRealtimeMillis - totalPauseRealtimeMillis) / 1000L).toInt().coerceAtLeast(0)
                val remaining = (totalSessionSeconds - realElapsed).coerceAtLeast(0)
                savedRemainingSeconds = remaining
                _state.value = TimerState.Running(remaining, totalSessionSeconds)
                if (remaining <= 0) break
                delay(1000L)
            }
            if (isActive) {
                _state.value = TimerState.Completed
            }
        }
    }
    
    /**
     * 启动计时器（增强版本，带进度追踪）
     * 
     * @param path 旅程路径
     * @param durationSeconds 总时长（秒）
     * @param scope 协程作用域
     */
    fun startWithProgress(
        path: PathResult,
        durationSeconds: Int,
        scope: CoroutineScope,
        segmentGeometries: List<List<GeoPoint>> = emptyList(),
    ) {
        timerJob?.cancel()
        resetOpenEndedInternal()
        totalSessionSeconds = durationSeconds
        savedRemainingSeconds = durationSeconds
        currentPath = path
        _livePath.value = path
        _liveSegmentGeometries.value = segmentGeometries
        currentSegmentTracks = segmentGeometries.map { TrackPolyline(it) }
        startRealtimeMillis = timeProvider()
        pauseStartRealtimeMillis = 0L
        totalPauseRealtimeMillis = 0L
        
        // 重置到站检测器
        arrivalDetector.reset()
        cityTransitionTracker?.reset()
        weatherManager?.setJourneyActive(true)
        
        // 标记起始站点为已到达
        path.path.firstOrNull()?.let { startStation ->
            arrivalDetector.markAsArrived(startStation.id)
        }

        _state.value = TimerState.Running(durationSeconds, totalSessionSeconds)
        // 立即渲染初始位置，避免第一秒内进度为空
        _progress.value = progressTracker.calculateProgress(
            path = path,
            elapsedSeconds = 0,
            totalSeconds = totalSessionSeconds,
        )

        timerJob = runProgressLoop(path, scope)
    }

    /**
     * 启动「Just Go」开放式漫游模式：
     * 立即同步进入 Running(isOpenEnded = true) 防止与前台服务竞态，
     * 随后自动优先朝未去过的站点规划每一段区间，每到一站停靠后可由用户随时下车完成。
     */
    fun startOpenEnded(
        startStation: Station,
        scope: CoroutineScope,
        initialLeg: JustGoRoutePlanner.PlannedLeg? = null,
        historicallyVisitedIds: Set<String>? = null,
    ) {
        timerJob?.cancel()
        resetOpenEndedInternal()

        openEndedMode = true
        openEndedSavedElapsedSeconds = 0
        totalSessionSeconds = 0
        savedRemainingSeconds = 0
        startRealtimeMillis = timeProvider()
        pauseStartRealtimeMillis = 0L
        totalPauseRealtimeMillis = 0L

        openEndedStations.add(startStation)
        openEndedSessionVisited.add(startStation.id)
        if (historicallyVisitedIds != null) {
            openEndedHistoricalVisited = historicallyVisitedIds
            openEndedNeedsVisitedLoad = false
        } else {
            openEndedHistoricalVisited = emptySet()
            openEndedNeedsVisitedLoad = true
        }

        arrivalDetector.reset()
        arrivalDetector.markAsArrived(startStation.id)
        cityTransitionTracker?.reset()
        weatherManager?.setJourneyActive(true)

        if (initialLeg != null) {
            appendOpenEndedLeg(initialLeg)
        } else {
            publishOpenEndedPath()
        }

        val initialRemaining = openEndedLegDurationsSec.firstOrNull() ?: 0
        savedRemainingSeconds = initialRemaining
        _state.value = TimerState.Running(
            remainingSeconds = initialRemaining,
            totalSeconds = initialRemaining,
            elapsedSeconds = 0,
            isOpenEnded = true,
        )

        if (openEndedEdges.isNotEmpty()) {
            val firstEdge = openEndedEdges.first()
            _progress.value = JourneyProgress(
                currentSegmentIndex = 0,
                progressInSegment = 0f,
                currentSpeed = 0f,
                distanceTraveled = 0f,
                totalDistance = firstEdge.distanceKm.toFloat(),
                overallProgress = 0f,
                nextStation = firstEdge.to,
                completedStations = listOf(startStation),
                isApproachingStation = false,
                currentSegmentStartStation = startStation,
                currentSegmentEndStation = firstEdge.to,
                distanceInCurrentSegment = 0f,
                currentSegmentTotalDistance = firstEdge.distanceKm.toFloat(),
                isDwelling = false,
                legDurationSec = initialRemaining,
            )
        } else {
            _progress.value = null
        }

        timerJob = runOpenEndedLoop(scope)
    }

    /**
     * 从持久化检查点恢复「Just Go」开放式漫游旅程。
     */
    fun restoreOpenEnded(
        savedPath: PathResult,
        elapsedSeconds: Int,
        scope: CoroutineScope,
        segmentGeometries: List<List<GeoPoint>> = emptyList(),
    ) {
        val startStation = savedPath.path.firstOrNull() ?: return
        timerJob?.cancel()
        resetOpenEndedInternal()

        openEndedMode = true
        val clampedElapsed = elapsedSeconds.coerceAtLeast(0)
        _progress.value = null
        openEndedSavedElapsedSeconds = clampedElapsed
        totalSessionSeconds = 0
        savedRemainingSeconds = 0
        pauseStartRealtimeMillis = 0L
        totalPauseRealtimeMillis = 0L
        startRealtimeMillis = timeProvider() - (clampedElapsed * 1000L)

        openEndedStations.add(startStation)
        openEndedSessionVisited.add(startStation.id)
        openEndedNeedsVisitedLoad = true

        arrivalDetector.reset()
        arrivalDetector.markAsArrived(startStation.id)
        cityTransitionTracker?.reset()
        weatherManager?.setJourneyActive(true)

        for (i in savedPath.edges.indices) {
            val edge = savedPath.edges[i]
            val geom = segmentGeometries.getOrNull(i) ?: listOf(
                GeoPoint(edge.from.lat, edge.from.lng),
                GeoPoint(edge.to.lat, edge.to.lng),
            )
            appendOpenEndedLeg(JustGoRoutePlanner.PlannedLeg(edge = edge, geometry = geom))
        }
        publishOpenEndedPath()

        // 预先对齐已路过的到达/发车事件计数，防止恢复后重播旧站广播
        var cursor = 0
        var passedArrivals = 0
        var passedDepartures = 0
        for (i in openEndedEdges.indices) {
            val legDur = openEndedLegDurationsSec[i]
            if (clampedElapsed < cursor + legDur) break
            cursor += legDur
            passedArrivals = i + 1
            arrivalDetector.markAsArrived(openEndedStations[i + 1].id)
            val dwellDur = openEndedDwellDurationsSec[i]
            if (clampedElapsed < cursor + dwellDur) break
            cursor += dwellDur
            passedDepartures = i + 1
        }
        openEndedEmittedArrivalCount = passedArrivals
        openEndedEmittedDepartureCount = passedDepartures
        _reachedStations.value = if (passedArrivals > 0) {
            openEndedStations.subList(1, (passedArrivals + 1).coerceAtMost(openEndedStations.size)).toList()
        } else {
            emptyList()
        }

        _state.value = TimerState.Running(
            remainingSeconds = 0,
            totalSeconds = 0,
            elapsedSeconds = clampedElapsed,
            isOpenEnded = true,
        )

        timerJob = runOpenEndedLoop(scope)
    }

    /**
     * 在「Just Go」模式下于最近到达的车站下车完成旅程。
     * 仅在至少抵达 1 座车站后才返回有效结果，并将路径精确截断至该站。
     */
    fun completeOpenEnded(): OpenEndedCompletionResult? {
        return prepareOpenEndedCompletion()?.also(::applyOpenEndedCompletion)
    }

    /** Prepare the exact ticket without stopping the timer while a remote finish is being saved. */
    internal fun prepareOpenEndedCompletion(): OpenEndedCompletionResult? {
        if (!openEndedMode) return null
        val reached = _reachedStations.value
        if (reached.isEmpty()) return null

        val alightedStation = reached.last()
        val stationCount = (reached.size + 1).coerceAtMost(openEndedStations.size)
        if (stationCount < 2) return null

        val finalElapsed = computeCurrentElapsedSeconds().coerceAtLeast(openEndedSavedElapsedSeconds)
        val finalDelay = delayMinutes
        val finalStations = openEndedStations.take(stationCount)
        val finalEdges = openEndedEdges.take(stationCount - 1)
        val finalSegments = openEndedGeometries.take(stationCount - 1)
        val totalDistance = finalEdges.sumOf { it.distanceKm }
        val durationMin = (finalElapsed / 60).coerceAtLeast(1)

        val completedPath = PathResult(
            path = finalStations,
            totalDistanceKm = totalDistance,
            totalDurationMin = durationMin,
            edges = finalEdges,
        )

        return OpenEndedCompletionResult(
            endStation = alightedStation,
            completedPath = completedPath,
            completedSegments = finalSegments,
            elapsedSeconds = finalElapsed,
            delayMinutes = finalDelay,
        )
    }

    internal fun applyOpenEndedCompletion(result: OpenEndedCompletionResult) {
        timerJob?.cancel()
        weatherCheckJob?.cancel()
        openEndedMode = false
        currentPath = result.completedPath
        _livePath.value = result.completedPath
        _liveSegmentGeometries.value = result.completedSegments
        currentSegmentTracks = result.completedSegments.map { TrackPolyline(it) }
        savedRemainingSeconds = 0
        totalSessionSeconds = result.elapsedSeconds
        _progress.value = progressTracker.calculateProgress(
            path = result.completedPath,
            elapsedSeconds = result.elapsedSeconds.coerceAtLeast(1),
            totalSeconds = result.elapsedSeconds.coerceAtLeast(1),
        )
        _state.value = TimerState.Completed
        weatherManager?.setJourneyActive(false)
    }

    fun pause() {
        // 空闲状态下暂停没有意义，避免之后 resume() 启动一个 0 秒计时器
        if (_state.value is TimerState.Idle) return
        if (openEndedMode) {
            openEndedSavedElapsedSeconds = computeCurrentElapsedSeconds()
        }
        if (pauseStartRealtimeMillis == 0L) {
            pauseStartRealtimeMillis = timeProvider()
        }
        timerJob?.cancel()
        _state.value = TimerState.Paused
    }

    fun resume(scope: CoroutineScope) {
        val current = _state.value
        if (current is TimerState.Paused) {
            if (pauseStartRealtimeMillis > 0L) {
                totalPauseRealtimeMillis += (timeProvider() - pauseStartRealtimeMillis)
                pauseStartRealtimeMillis = 0L
            }
            if (openEndedMode) {
                timerJob?.cancel()
                _state.value = TimerState.Running(
                    remainingSeconds = savedRemainingSeconds,
                    totalSeconds = totalSessionSeconds,
                    elapsedSeconds = openEndedSavedElapsedSeconds,
                    isOpenEnded = true,
                )
                timerJob = runOpenEndedLoop(scope)
                return
            }
            val path = currentPath
            if (path != null) {
                // 使用原始总时长和剩余时间继续运行，保持进度连续性
                resumeWithProgress(path, savedRemainingSeconds, totalSessionSeconds, scope)
            } else {
                // 否则使用基础版本，保留原始总时长
                startBasic(savedRemainingSeconds, totalSessionSeconds, scope)
            }
        }
    }

    private fun resumeWithProgress(
        path: PathResult,
        remainingSeconds: Int,
        totalSeconds: Int,
        scope: CoroutineScope
    ) {
        timerJob?.cancel()
        _state.value = TimerState.Running(remainingSeconds, totalSeconds)
        timerJob = runProgressLoop(path, scope)
    }

    /**
     * 将正在运行的计时器接管并绑定到更长生命周期的作用域（如前台服务的 serviceScope），
     * 确保 Activity 销毁后前台服务依然能精准驱动倒计时并在到站时触发完成。
     */
    fun bindScope(newScope: CoroutineScope) {
        if (_state.value !is TimerState.Running) return
        if (openEndedMode) {
            timerJob?.cancel()
            timerJob = runOpenEndedLoop(newScope)
            return
        }
        val path = currentPath
        if (path != null) {
            timerJob?.cancel()
            timerJob = runProgressLoop(path, newScope)
        }
    }

    private fun computeCurrentElapsedSeconds(): Int {
        if (startRealtimeMillis == 0L) return openEndedSavedElapsedSeconds
        val pauseOffset = if (_state.value is TimerState.Paused && pauseStartRealtimeMillis > 0L) {
            timeProvider() - pauseStartRealtimeMillis
        } else 0L
        return ((timeProvider() - startRealtimeMillis - totalPauseRealtimeMillis - pauseOffset) / 1000L)
            .toInt()
            .coerceAtLeast(0)
    }

    private fun resetOpenEndedInternal() {
        openEndedMode = false
        openEndedSavedElapsedSeconds = 0
        openEndedStations.clear()
        openEndedEdges.clear()
        openEndedGeometries.clear()
        openEndedLegDurationsSec.clear()
        openEndedDwellDurationsSec.clear()
        openEndedHistoricalVisited = emptySet()
        openEndedSessionVisited.clear()
        openEndedEmittedArrivalCount = 0
        openEndedEmittedDepartureCount = 0
        openEndedNeedsVisitedLoad = false
        _reachedStations.value = emptyList()
    }

    private fun appendOpenEndedLeg(leg: JustGoRoutePlanner.PlannedLeg) {
        openEndedStations.add(leg.edge.to)
        openEndedEdges.add(leg.edge)
        openEndedGeometries.add(leg.geometry)
        openEndedLegDurationsSec.add((leg.edge.durationMin * 60).coerceAtLeast(60))
        openEndedDwellDurationsSec.add((TrainSpeedModel.dwellMinutesFor(leg.edge.to.id) * 60).coerceAtLeast(60))
        openEndedSessionVisited.add(leg.edge.to.id)
        publishOpenEndedPath()
    }

    private fun publishOpenEndedPath() {
        val totalDistance = openEndedEdges.sumOf { it.distanceKm }
        val totalMin = openEndedEdges.sumOf { it.durationMin }
        val path = PathResult(
            path = openEndedStations.toList(),
            totalDistanceKm = totalDistance,
            totalDurationMin = totalMin,
            edges = openEndedEdges.toList(),
        )
        currentPath = path
        _livePath.value = path
        val geoms = openEndedGeometries.toList()
        _liveSegmentGeometries.value = geoms
        currentSegmentTracks = geoms.map { TrackPolyline(it) }
    }

    private fun runOpenEndedLoop(scope: CoroutineScope): Job {
        return scope.launch {
            if (openEndedNeedsVisitedLoad) {
                openEndedHistoricalVisited = justGoRoutePlanner?.loadVisitedStationIds().orEmpty()
                openEndedNeedsVisitedLoad = false
            }

            while (isActive && openEndedMode) {
                val now = timeProvider()
                val realElapsed = ((now - startRealtimeMillis - totalPauseRealtimeMillis) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
                openEndedSavedElapsedSeconds = realElapsed

                // 确保至少有第一段线路
                if (openEndedEdges.isEmpty()) {
                    val startStation = openEndedStations.firstOrNull()
                    val firstLeg = if (startStation != null) {
                        justGoRoutePlanner?.pickNextLeg(
                            currentStation = startStation,
                            previousStationId = null,
                            historicallyVisitedIds = openEndedHistoricalVisited,
                            sessionVisitedIds = openEndedSessionVisited,
                        )
                    } else null
                    if (firstLeg != null) {
                        appendOpenEndedLeg(firstLeg)
                    } else {
                        _state.value = TimerState.Running(
                            remainingSeconds = 0,
                            totalSeconds = 0,
                            elapsedSeconds = realElapsed,
                            isOpenEnded = true,
                        )
                        delay(1000L)
                        continue
                    }
                }

                // 沿开放时间轴推进（自动补齐锁屏休眠期间跨越的多个站与停靠）
                var cursor = 0
                var accDist = 0f
                var segIndex = 0
                var resolvedProgress: JourneyProgress? = null
                var legRemaining = 0
                var legTotal = 0

                while (isActive && openEndedMode) {
                    val legDur = openEndedLegDurationsSec[segIndex]
                    val edge = openEndedEdges[segIndex]
                    val segDist = edge.distanceKm.toFloat().coerceAtLeast(1f)
                    val totalPathDist = openEndedEdges.sumOf { it.distanceKm }.toFloat().coerceAtLeast(segDist)

                    if (realElapsed < cursor + legDur) {
                        // 正在第 segIndex 段行驶
                        val elapsedInLeg = (realElapsed - cursor).coerceAtLeast(0)
                        val fraction = (elapsedInLeg.toFloat() / legDur.toFloat()).coerceIn(0f, 1f)
                        val distInSeg = fraction * segDist
                        val speed = openEndedSpeedModel.calculateSpeed(
                            distanceInSegment = distInSeg,
                            segmentTotalDistance = segDist,
                            elapsedSeconds = realElapsed,
                            maxSpeedKmh = edge.maxSpeedKmh.toFloat(),
                        )
                        val isApproaching = openEndedSpeedModel.isApproachingStation(
                            distanceInSegment = distInSeg,
                            segmentTotalDistance = segDist,
                        )
                        val segmentCount = openEndedEdges.size.coerceAtLeast(1)
                        val overall = (segIndex.toFloat() + fraction) / segmentCount.toFloat()
                        val reached = openEndedStations.subList(1, segIndex + 1).toList()
                        if (_reachedStations.value.size != reached.size) {
                            _reachedStations.value = reached
                        }
                        if (openEndedEmittedArrivalCount < segIndex) {
                            openEndedEmittedArrivalCount = segIndex
                            val lastArrived = openEndedStations[segIndex]
                            arrivalDetector.markAsArrived(lastArrived.id)
                            _stationArrival.emit(lastArrived)
                        }

                        legRemaining = (legDur - elapsedInLeg).coerceAtLeast(0)
                        legTotal = legDur
                        resolvedProgress = JourneyProgress(
                            currentSegmentIndex = segIndex,
                            progressInSegment = fraction,
                            currentSpeed = speed,
                            distanceTraveled = accDist + distInSeg,
                            totalDistance = totalPathDist,
                            overallProgress = overall,
                            nextStation = edge.to,
                            completedStations = openEndedStations.take(segIndex + 1),
                            isApproachingStation = isApproaching,
                            currentSegmentStartStation = edge.from,
                            currentSegmentEndStation = edge.to,
                            distanceInCurrentSegment = distInSeg,
                            currentSegmentTotalDistance = segDist,
                            isDwelling = false,
                            legStartElapsedSec = cursor,
                            legDurationSec = legDur,
                        )
                        break
                    }

                    // 已抵达第 segIndex + 1 座车站
                    cursor += legDur
                    accDist += segDist
                    val arrivedStation = openEndedStations[segIndex + 1]
                    val reached = openEndedStations.subList(1, segIndex + 2).toList()
                    if (_reachedStations.value.size != reached.size) {
                        _reachedStations.value = reached
                    }
                    if (openEndedEmittedArrivalCount < segIndex + 1) {
                        openEndedEmittedArrivalCount = segIndex + 1
                        arrivalDetector.markAsArrived(arrivedStation.id)
                        _stationArrival.emit(arrivedStation)
                    }

                    val dwellDur = openEndedDwellDurationsSec[segIndex]
                    if (realElapsed < cursor + dwellDur) {
                        // 正在站点停靠
                        val segmentCount = openEndedEdges.size.coerceAtLeast(1)
                        val isLastPlanned = segIndex == segmentCount - 1
                        val overall = (segIndex + 1).toFloat() / segmentCount.toFloat()
                        legRemaining = (cursor + dwellDur - realElapsed).coerceAtLeast(0)
                        legTotal = dwellDur
                        resolvedProgress = JourneyProgress(
                            currentSegmentIndex = if (isLastPlanned) segIndex else segIndex + 1,
                            progressInSegment = if (isLastPlanned) 1f else 0f,
                            currentSpeed = 0f,
                            distanceTraveled = accDist,
                            totalDistance = totalPathDist,
                            overallProgress = overall,
                            nextStation = openEndedStations.getOrNull(segIndex + 2),
                            completedStations = openEndedStations.take(segIndex + 2),
                            isApproachingStation = false,
                            currentSegmentStartStation = arrivedStation,
                            currentSegmentEndStation = openEndedStations.getOrNull(segIndex + 2) ?: arrivedStation,
                            // 未规划下一段时仍沿用来向轨迹，天气和日照应定位在该段末端。
                            distanceInCurrentSegment = if (isLastPlanned) segDist else 0f,
                            currentSegmentTotalDistance = openEndedEdges.getOrNull(segIndex + 1)?.distanceKm?.toFloat() ?: segDist,
                            isDwelling = true,
                            dwellUntilElapsedSec = cursor + dwellDur,
                        )
                        break
                    }

                    // 停靠结束，向下一站继续延伸
                    cursor += dwellDur
                    if (segIndex + 1 >= openEndedEdges.size) {
                        val nextLeg = justGoRoutePlanner?.pickNextLeg(
                            currentStation = arrivedStation,
                            previousStationId = openEndedStations[segIndex].id,
                            historicallyVisitedIds = openEndedHistoricalVisited,
                            sessionVisitedIds = openEndedSessionVisited,
                        )
                        if (nextLeg != null) {
                            appendOpenEndedLeg(nextLeg)
                        } else {
                            // 孤立站点无法继续延伸时平稳停靠在当前站
                            val segmentCount = openEndedEdges.size.coerceAtLeast(1)
                            legRemaining = 0
                            legTotal = dwellDur
                            resolvedProgress = JourneyProgress(
                                currentSegmentIndex = segIndex,
                                progressInSegment = 1f,
                                currentSpeed = 0f,
                                distanceTraveled = accDist,
                                totalDistance = totalPathDist,
                                overallProgress = 1f,
                                nextStation = null,
                                completedStations = openEndedStations.toList(),
                                isApproachingStation = false,
                                currentSegmentStartStation = arrivedStation,
                                currentSegmentEndStation = arrivedStation,
                                distanceInCurrentSegment = segDist,
                                currentSegmentTotalDistance = segDist,
                                isDwelling = true,
                            )
                            break
                        }
                    }

                    if (openEndedEmittedDepartureCount < segIndex + 1) {
                        openEndedEmittedDepartureCount = segIndex + 1
                        _stationDeparture.emit(arrivedStation)
                    }
                    segIndex++
                }

                savedRemainingSeconds = legRemaining
                totalSessionSeconds = legTotal
                _state.value = TimerState.Running(
                    remainingSeconds = legRemaining,
                    totalSeconds = legTotal,
                    elapsedSeconds = realElapsed,
                    isOpenEnded = true,
                )

                resolvedProgress?.let { progress ->
                    _progress.value = progress
                    dispatchWeatherAndCityTransition(progress, scope)

                    val upcomingStation = arrivalDetector.checkUpcomingArrival(progress)
                    if (upcomingStation != null) {
                        _upcomingArrival.emit(upcomingStation)
                        prefetchUpcomingWeather(upcomingStation, scope)
                    }
                }

                delay(1000L)
            }
        }
    }

    private fun dispatchWeatherAndCityTransition(
        currentProgress: JourneyProgress,
        scope: CoroutineScope,
    ) {
        val startStation = currentProgress.currentSegmentStartStation
        val endStation = currentProgress.currentSegmentEndStation
        if (startStation != null && endStation != null && cityTransitionTracker != null) {
            val segTotalDist = currentProgress.currentSegmentTotalDistance.toDouble()
            if (segTotalDist > 0 && (weatherCheckJob == null || weatherCheckJob?.isActive != true)) {
                val curDist = currentProgress.distanceInCurrentSegment.toDouble()
                val curFrac = (curDist / segTotalDist).coerceIn(0.0, 1.0)
                val segTrack = currentSegmentTracks.getOrNull(currentProgress.currentSegmentIndex)
                val curLat: Double
                val curLng: Double
                val aheadLat: Double
                val aheadLng: Double
                if (segTrack != null && segTrack.points.size >= 2 && segTrack.totalKm > 1e-6) {
                    val curKmOnTrack = curFrac * segTrack.totalKm
                    val curPt = segTrack.pointAtDistanceKm(curKmOnTrack)
                    val aheadPt = segTrack.pointAtDistanceKm(
                        (curKmOnTrack + CityTransitionTracker.LOOKAHEAD_DISTANCE_KM)
                            .coerceAtMost(segTrack.totalKm)
                    )
                    curLat = curPt.lat
                    curLng = curPt.lng
                    aheadLat = aheadPt.lat
                    aheadLng = aheadPt.lng
                } else {
                    curLat = startStation.lat + (endStation.lat - startStation.lat) * curFrac
                    curLng = startStation.lng + (endStation.lng - startStation.lng) * curFrac

                    val aheadDist = (curDist + CityTransitionTracker.LOOKAHEAD_DISTANCE_KM).coerceAtMost(segTotalDist)
                    val aheadFrac = aheadDist / segTotalDist
                    aheadLat = startStation.lat + (endStation.lat - startStation.lat) * aheadFrac
                    aheadLng = startStation.lng + (endStation.lng - startStation.lng) * aheadFrac
                }

                weatherManager?.updateCoordinates(curLat, curLng)
                weatherCheckJob = scope.launch {
                    val aheadWeather = cityTransitionTracker.checkApproachingBoundary(
                        currentLat = curLat,
                        currentLon = curLng,
                        aheadLat = aheadLat,
                        aheadLon = aheadLng,
                    )
                    if (aheadWeather != null) {
                        weatherManager?.setJourneyWeather(aheadWeather)
                    }

                    val transition = cityTransitionTracker.onLocationUpdate(curLat, curLng)
                    if (transition != null) {
                        _cityTransition.emit(transition)
                        weatherManager?.setJourneyWeather(transition.weather)
                    }
                }
            }
        }
    }

    private fun prefetchUpcomingWeather(upcomingStation: Station, scope: CoroutineScope) {
        weatherRepository?.let { repo ->
            scope.launch {
                val weather = repo.getWeather(upcomingStation.lat, upcomingStation.lng)
                if (weather != null) {
                    weatherManager?.setJourneyWeather(weather)
                }
                if (weather != null && cityTransitionTracker != null) {
                    val transition = cityTransitionTracker.onLocationUpdate(upcomingStation.lat, upcomingStation.lng)
                    if (transition != null) {
                        _cityTransition.emit(transition)
                        weatherManager?.setJourneyWeather(transition.weather)
                    }
                }
            }
        }
    }

    /**
     * 统一的进度计时循环，使用 timeProvider() 测量真实时间。
     */
    private fun runProgressLoop(
        path: PathResult,
        scope: CoroutineScope,
    ): Job {
        return scope.launch {
        val totalSeconds = totalSessionSeconds

        while (isActive) {
            val now = timeProvider()
            val realElapsed = ((now - startRealtimeMillis - totalPauseRealtimeMillis) / 1000L).toInt().coerceAtLeast(0)
            val remaining = (totalSeconds - realElapsed).coerceAtLeast(0)
            savedRemainingSeconds = remaining

            // 计算已经过的时间：使用真实已流逝秒数
            val elapsedSeconds = (totalSeconds - remaining).coerceIn(0, totalSeconds)

            // 更新计时器状态
            _state.value = TimerState.Running(remaining, totalSeconds)

            // 计算并更新进度
            val previousProgress = _progress.value
            val currentProgress = progressTracker.calculateProgress(
                path = path,
                elapsedSeconds = elapsedSeconds,
                totalSeconds = totalSeconds
            )
            _progress.value = currentProgress

            // 将跨城/前瞻天气网络查询解耦到独立非阻塞协程（若上次请求未完成则跳过本次，绝不卡死 1 秒倒计时循环）
            dispatchWeatherAndCityTransition(currentProgress, scope)

            // 检测停靠结束（发车）：上一秒还在停靠，本秒开始行驶
            if (previousProgress != null &&
                previousProgress.isDwelling &&
                !currentProgress.isDwelling
            ) {
                previousProgress.currentSegmentStartStation?.let { _stationDeparture.emit(it) }
            }

            // 检测站点到达
            val arrivedStation = arrivalDetector.checkArrival(currentProgress)
            if (arrivedStation != null) {
                _stationArrival.emit(arrivedStation)
            }

            // 检测即将到达
            val upcomingStation = arrivalDetector.checkUpcomingArrival(currentProgress)
            if (upcomingStation != null) {
                _upcomingArrival.emit(upcomingStation)
                prefetchUpcomingWeather(upcomingStation, scope)
            }

            if (remaining <= 0) {
                break
            }

            delay(1000L)
        }

        if (isActive) {
            _state.value = TimerState.Completed
            weatherManager?.setJourneyActive(false)

            // 完成时的最终进度
            val finalProgress = progressTracker.calculateProgress(
                path = path,
                elapsedSeconds = totalSeconds,
                totalSeconds = totalSeconds
            )
            _progress.value = finalProgress
        }
    }
    }

    fun stop() {
        timerJob?.cancel()
        weatherCheckJob?.cancel()
        resetOpenEndedInternal()
        pauseStartRealtimeMillis = 0L
        totalPauseRealtimeMillis = 0L
        startRealtimeMillis = 0L
        _state.value = TimerState.Idle
        _progress.value = null
        currentPath = null
        _livePath.value = null
        _liveSegmentGeometries.value = emptyList()
        currentSegmentTracks = emptyList()
        arrivalDetector.reset()
        cityTransitionTracker?.reset()
        weatherManager?.setJourneyActive(false)
    }

    /**
     * 从持久化检查点恢复旅程。
     *
     * 与 [startWithProgress] 不同：总时长与剩余时间独立指定，
     * 已路过的站点不会对齐重放到达事件。
     *
     * @param path 旅程路径
     * @param totalSeconds 原始总时长（秒）
     * @param remainingSeconds 检查点记录的剩余时间（秒）
     * @param scope 协程作用域
     */
    fun restoreProgress(
        path: PathResult,
        totalSeconds: Int,
        remainingSeconds: Int,
        scope: CoroutineScope,
        segmentGeometries: List<List<GeoPoint>> = emptyList(),
    ) {
        timerJob?.cancel()
        resetOpenEndedInternal()
        pauseStartRealtimeMillis = 0L
        totalPauseRealtimeMillis = 0L
        totalSessionSeconds = totalSeconds
        savedRemainingSeconds = remainingSeconds
        currentPath = path
        _livePath.value = path
        _liveSegmentGeometries.value = segmentGeometries
        currentSegmentTracks = segmentGeometries.map { TrackPolyline(it) }

        val clampedRemaining = remainingSeconds.coerceIn(0, totalSeconds)
        val elapsedSeconds = totalSeconds - clampedRemaining
        startRealtimeMillis = timeProvider() - (elapsedSeconds * 1000L)

        arrivalDetector.reset()
        path.path.firstOrNull()?.let { arrivalDetector.markAsArrived(it.id) }
        cityTransitionTracker?.reset()
        weatherManager?.setJourneyActive(true)

        val initialProgress = progressTracker.calculateProgress(
            path = path,
            elapsedSeconds = elapsedSeconds,
            totalSeconds = totalSeconds,
        )
        arrivalDetector.syncToProgress(initialProgress)

        _state.value = if (clampedRemaining > 0) {
            TimerState.Running(clampedRemaining, totalSeconds)
        } else {
            TimerState.Completed
        }
        _progress.value = initialProgress

        if (clampedRemaining > 0) {
            timerJob = runProgressLoop(path, scope)
        }
    }
    
    /**
     * 获取当前进度（如果有）
     */
    fun getCurrentProgress(): JourneyProgress? {
        return _progress.value
    }
    
    /**
     * 获取剩余时间（秒）
     */
    fun getRemainingSeconds(): Int {
        return savedRemainingSeconds
    }

    /**
     * 获取已流逝时间（秒）
     */
    fun getElapsedSeconds(): Int {
        return if (openEndedMode) {
            computeCurrentElapsedSeconds().coerceAtLeast(openEndedSavedElapsedSeconds)
        } else {
            (totalSessionSeconds - savedRemainingSeconds).coerceAtLeast(0)
        }
    }

    fun updateSegmentGeometries(segmentGeometries: List<List<GeoPoint>>) {
        _liveSegmentGeometries.value = segmentGeometries
        currentSegmentTracks = segmentGeometries.map { TrackPolyline(it) }
    }

    /**
     * 获取当前路径信息（用于完成恢复）
     */
    fun getCurrentPath(): PathResult? {
        return currentPath
    }
}

