package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.preferences.UserPreferencesRepository
import com.hsr.railfocus.data.remote.presence.PassengerSyncApi
import com.hsr.railfocus.data.remote.presence.PassengerSyncGateway
import com.hsr.railfocus.data.remote.presence.PresenceApiResult
import com.hsr.railfocus.data.remote.presence.PresenceSyncRequest
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.FocusName
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.JourneyCompanions
import com.hsr.railfocus.domain.model.PassengerActivityMapper
import com.hsr.railfocus.domain.model.PassengerDeltaEvent
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.domain.model.PassengerSeatClass
import com.hsr.railfocus.domain.model.PassengerSyncState
import com.hsr.railfocus.domain.model.TrainRoomSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 专注旅程的异步同车乘客同步协调器。
 *
 * 规则：
 * 1. 关闭同步时只显示站序，开启但未登录时进入 [PassengerSyncState.RequiresLogin]，不发起匿名同步；
 * 2. 弱网/断网优雅降级为 [PassengerSyncState.Offline] 并指数退避，绝不干扰本地专注计时；
 * 3. 切站时立即触发一次 `segment_change` 同步（防抖 2s），其余时间遵从服务端 `nextPollSec` 心跳；
 * 4. 旅程结束或取消时尽力发送 `alight` 立即离车，不留僵尸人数。
 */
@Singleton
class PassengerSyncCoordinator internal constructor(
    private val gateway: PassengerSyncGateway,
    private val authStateFlow: StateFlow<AuthState>,
    private val accessTokenProvider: suspend (forceRefresh: Boolean) -> String?,
    syncEnabledFlow: Flow<Boolean>,
    private val nowProvider: () -> Long,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(
        api: PassengerSyncApi,
        authRepository: AuthRepository,
        preferencesRepository: UserPreferencesRepository,
    ) : this(
        gateway = api,
        authStateFlow = authRepository.authState,
        accessTokenProvider = authRepository::getValidAccessToken,
        syncEnabledFlow = preferencesRepository.passengerSyncEnabled,
        nowProvider = System::currentTimeMillis,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )

    data class JourneySyncContext(
        val sessionId: String,
        val startStationName: String,
        val endStationName: String,
        val currentStationName: String,
        val nextStationName: String,
        val lineKey: String,
        val activityCode: String,
        val seatClass: PassengerSeatClass,
        val focusName: String,
        val isPaused: Boolean = false,
    ) {
        val segmentKey: String
            get() {
                val from = currentStationName.ifBlank { startStationName }
                val to = nextStationName.ifBlank { endStationName }
                return when {
                    from.isNotBlank() && to.isNotBlank() && from != to -> "$from->$to"
                    from.isNotBlank() -> from
                    else -> ""
                }
            }
    }

    private val _syncState = MutableStateFlow<PassengerSyncState>(PassengerSyncState.RequiresLogin)
    val syncState: StateFlow<PassengerSyncState> = _syncState.asStateFlow()

    private val activeContext = MutableStateFlow<JourneySyncContext?>(null)
    // 本机设置尚未读出时不发起同步，也不把加载中误报为用户已关闭。
    private val syncEnabled: StateFlow<Boolean?> = if (syncEnabledFlow is StateFlow<Boolean>) {
        syncEnabledFlow
    } else {
        syncEnabledFlow.stateIn(scope, SharingStarted.Lazily, null)
    }
    private var watcherJob: Job? = null
    private var heartbeatJob: Job? = null
    private var segmentTriggerJob: Job? = null

    private val writeMutex = Mutex()
    // 仅在写锁内读写。只有实际发起过共享的旅程才需要发送下车请求。
    private var sharedSessionId: String? = null
    @Volatile private var lastSnapshot: TrainRoomSnapshot? = null
    private var lastPeersById: Map<String, PassengerPeer> = emptyMap()
    private var consecutiveFailures: Int = 0
    private var nextPollSec: Int = DEFAULT_POLL_SEC

    /** 专注开始或恢复时挂载同车同步上下文 */
    fun startSession(
        startStationName: String,
        endStationName: String,
        currentStationName: String?,
        nextStationName: String?,
        lineKey: String?,
        focusType: FocusType?,
        seatClass: PassengerSeatClass = PassengerSeatClass.SECOND,
    ) {
        if (activeContext.value != null) stopSession()
        val ctx = JourneySyncContext(
            sessionId = UUID.randomUUID().toString(),
            startStationName = startStationName.trim(),
            endStationName = endStationName.trim(),
            currentStationName = currentStationName?.trim().orEmpty(),
            nextStationName = nextStationName?.trim().orEmpty(),
            lineKey = lineKey?.trim().orEmpty(),
            activityCode = PassengerActivityMapper.fromFocusType(focusType).code,
            seatClass = seatClass,
            focusName = FocusName.forBubble(focusType?.displayName),
            isPaused = false,
        )
        lastSnapshot = null
        lastPeersById = emptyMap()
        consecutiveFailures = 0
        nextPollSec = DEFAULT_POLL_SEC
        activeContext.value = ctx
        _syncState.value = PassengerSyncState.Connecting
        ensureWatcherRunning()
    }

    /** 列车经过站点切换或暂停状态变化时更新上下文 */
    fun updateProgress(
        currentStationName: String?,
        nextStationName: String?,
        lineKey: String? = null,
        isPaused: Boolean = false,
    ) {
        val current = activeContext.value ?: return
        val newCur = currentStationName?.trim().orEmpty()
        val newNext = nextStationName?.trim().orEmpty()
        val newLine = lineKey?.trim().takeIf { !it.isNullOrEmpty() } ?: current.lineKey
        val updated = current.copy(
            currentStationName = newCur.ifEmpty { current.currentStationName },
            nextStationName = newNext.ifEmpty { current.nextStationName },
            lineKey = newLine,
            isPaused = isPaused,
        )
        val segmentChanged = updated.segmentKey != current.segmentKey
        activeContext.value = updated

        if (segmentChanged && _syncState.value is PassengerSyncState.Active) {
            // 2 秒防抖后立即上报切站，快速切入新区间车厢
            segmentTriggerJob?.cancel()
            segmentTriggerJob = scope.launch {
                delay(2_000L)
                performSyncOnce(action = "segment_change")
            }
        }
    }

    /** 本地计时立即结束。下车回执包括最后一次心跳后短暂同车的旅客。 */
    fun stopSession(onCompanions: ((JourneyCompanions) -> Unit)? = null) {
        val ending = activeContext.value
        val snapshot = lastSnapshot
        activeContext.value = null
        stopHeartbeat()
        lastSnapshot = null
        lastPeersById = emptyMap()
        consecutiveFailures = 0

        if (ending == null) return
        sendAlight(ending) { finalCount ->
            if (onCompanions == null) return@sendAlight
            // 缺少回执时只用已确认的累计数，不能把最后一个区间的人数当成全程人数。
            val count = finalCount ?: snapshot?.journeyPeerCount ?: return@sendAlight
            if (count <= 0) return@sendAlight
            val seeds = snapshot?.peers.orEmpty().asSequence()
                .filter { !it.isSelf && it.seatClass == ending.seatClass }
                .take(minOf(3, count))
                .map { it.avatarSeed }
                .toList()
            onCompanions(JourneyCompanions(count, seeds))
        }
    }

    private fun sendAlight(ending: JourneySyncContext, onResult: ((Int?) -> Unit)? = null) {
        val owner = (authStateFlow.value as? AuthState.LoggedIn)?.user?.id ?: return
        scope.launch {
            val count = writeMutex.withLock {
                if (sharedSessionId != ending.sessionId) return@launch
                sharedSessionId = null
                val token = accessTokenProvider(false) ?: return@withLock null
                if ((authStateFlow.value as? AuthState.LoggedIn)?.user?.id != owner) return@launch
                gateway.alight(token, ending.sessionId)
            }
            if ((authStateFlow.value as? AuthState.LoggedIn)?.user?.id == owner) onResult?.invoke(count)
        }
    }

    /** 可见时订阅区间变化。长轮询只读，不占用写锁，也不替代旅程心跳。 */
    suspend fun watchCarriage() {
        while (currentCoroutineContext().isActive) {
            val state = _syncState.value as? PassengerSyncState.Active
            val revision = state?.snapshot?.revision ?: 0L
            if (activeContext.value == null || revision <= 0L) {
                delay(1_000L)
                continue
            }
            syncOnce("watch", revision)
            // 预留正常心跳和切站的请求额度。
            delay(if ((state?.snapshot?.peers?.size ?: 0) > 24) 2_200L else 1_150L)
        }
    }

    /** 用户手动触发一次立即刷新（例如展开车厢泡泡面板时） */
    fun requestImmediateSync() {
        val ctx = activeContext.value ?: return
        if (authStateFlow.value !is AuthState.LoggedIn) return
        if (syncEnabled.value != true) return
        scope.launch {
            if (activeContext.value?.sessionId == ctx.sessionId) {
                performSyncOnce(action = "heartbeat")
            }
        }
    }

    private fun ensureWatcherRunning() {
        if (watcherJob?.isActive == true) return
        watcherJob = scope.launch {
            combine(authStateFlow, syncEnabled.filterNotNull(), activeContext) { auth, enabled, ctx ->
                Triple(auth, enabled, ctx)
            }.collect { (auth, enabled, ctx) ->
                if (ctx == null) {
                    stopHeartbeat()
                    return@collect
                }
                when {
                    !enabled -> {
                        if (heartbeatJob != null) sendAlight(ctx)
                        stopHeartbeat()
                        lastSnapshot = null
                        lastPeersById = emptyMap()
                        _syncState.value = PassengerSyncState.Disabled
                    }
                    auth !is AuthState.LoggedIn -> {
                        stopHeartbeat()
                        _syncState.value = PassengerSyncState.RequiresLogin
                    }
                    else -> {
                        startHeartbeatIfNeeded()
                    }
                }
            }
        }
    }

    private fun startHeartbeatIfNeeded() {
        if (heartbeatJob?.isActive == true) return
        _syncState.value = lastSnapshot?.let {
            PassengerSyncState.Active(snapshot = it, isStale = true)
        } ?: PassengerSyncState.Connecting

        heartbeatJob = scope.launch {
            performSyncOnce(action = "board")
            while (isActive && activeContext.value != null) {
                val baseSec = if (activeContext.value?.isPaused == true) {
                    (nextPollSec * 2).coerceAtMost(MAX_POLL_SEC)
                } else {
                    nextPollSec
                }
                val backoffMultiplier = when (consecutiveFailures) {
                    0 -> 1
                    1 -> 1
                    2 -> 2
                    else -> 3
                }
                val waitSec = (baseSec * backoffMultiplier).coerceIn(MIN_POLL_SEC, MAX_POLL_SEC)
                delay(waitSec * 1000L)
                if (!isActive || activeContext.value == null) break
                performSyncOnce(action = "heartbeat")
            }
        }
    }

    private fun stopHeartbeat() {
        segmentTriggerJob?.cancel()
        segmentTriggerJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    internal suspend fun performSyncOnce(action: String) {
        writeMutex.withLock {
            syncOnce(action, 0L)
        }
    }

    private suspend fun syncOnce(action: String, revision: Long) {
        val watching = revision > 0L
        val previous = lastSnapshot
        val ctx = activeContext.value ?: return
        if (syncEnabled.value != true) return
        val loggedIn = authStateFlow.value as? AuthState.LoggedIn
        if (loggedIn == null) {
            _syncState.value = PassengerSyncState.RequiresLogin
            return
        }

        fun canShare(): Boolean = syncEnabled.value == true &&
            activeContext.value?.sessionId == ctx.sessionId &&
            (authStateFlow.value as? AuthState.LoggedIn)?.user?.id == loggedIn.user.id

        if (!canShare()) return
        val token = accessTokenProvider(false)
        if (!canShare()) return
        if (token.isNullOrBlank()) {
            handleFailure()
            return
        }

        val req = PresenceSyncRequest(
            action = action,
            sessionId = ctx.sessionId,
            segmentKey = ctx.segmentKey,
            lineKey = ctx.lineKey,
            startStationId = ctx.startStationName,
            endStationId = ctx.endStationName,
            activityCode = ctx.activityCode,
            avatarSeed = loggedIn.user.avatarSeed,
            seatClass = ctx.seatClass.code,
            focusName = ctx.focusName,
            waitRevision = revision,
            includePeers = true,
        )

        if (!watching) sharedSessionId = ctx.sessionId
        var result = gateway.sync(token, req)
        if (result is PresenceApiResult.Unauthorized && canShare()) {
            val refreshed = accessTokenProvider(true)
            if (!canShare()) return
            result = if (!refreshed.isNullOrBlank()) {
                gateway.sync(refreshed, req)
            } else {
                PresenceApiResult.Unauthorized
            }
        }

        // 确保旅程在等待网络期间未被终止或切换
        currentCoroutineContext().ensureActive()
        if (!canShare()) return
        if (watching && (lastSnapshot !== previous || activeContext.value?.segmentKey != ctx.segmentKey)) return
        if (result is PresenceApiResult.Failure && result.code == "inactive_session" && watching) {
            performSyncOnce("heartbeat")
            return
        }
        if (result is PresenceApiResult.Failure && result.code == "snapshot_changed") {
            if (!watching) {
                segmentTriggerJob = scope.launch {
                    delay(2_100L)
                    if (activeContext.value?.sessionId == ctx.sessionId) performSyncOnce("heartbeat")
                }
            }
            return
        }

        when (result) {
            PresenceApiResult.Unchanged -> Unit
            is PresenceApiResult.Success -> {
                if (lastSnapshot !== previous && result.data.revision < (lastSnapshot?.revision ?: 0L)) return
                val snapshot = result.data
                consecutiveFailures = 0
                nextPollSec = snapshot.nextPollSec.coerceIn(MIN_POLL_SEC, MAX_POLL_SEC)

                val newPeersById = snapshot.peers.filterNot { it.isSelf }.associateBy { it.sessionId }
                val delta = if (lastSnapshot != null) {
                    computeDelta(previous = lastPeersById, current = newPeersById, nowMs = nowProvider())
                } else {
                    null
                }
                lastPeersById = newPeersById
                lastSnapshot = snapshot

                _syncState.value = PassengerSyncState.Active(
                    snapshot = snapshot,
                    latestDelta = delta,
                    isStale = false,
                )
            }
            is PresenceApiResult.Unauthorized -> {
                stopHeartbeat()
                _syncState.value = PassengerSyncState.RequiresLogin
            }
            is PresenceApiResult.RateLimited -> {
                nextPollSec = result.retryAfterSec.coerceIn(MIN_POLL_SEC, MAX_POLL_SEC)
                handleFailure()
            }
            is PresenceApiResult.Failure -> {
                if (watching) delay(4_000L) else handleFailure()
            }
        }
    }

    private fun handleFailure() {
        consecutiveFailures += 1
        _syncState.value = PassengerSyncState.Offline(lastSnapshot = lastSnapshot)
    }

    companion object {
        private const val DEFAULT_POLL_SEC = 45
        private const val MIN_POLL_SEC = 30
        private const val MAX_POLL_SEC = 120

        internal fun computeDelta(
            previous: Map<String, PassengerPeer>,
            current: Map<String, PassengerPeer>,
            nowMs: Long,
        ): PassengerDeltaEvent? {
            val boarded = current.filterKeys { it !in previous }.values.toList()
            val alighted = previous.filterKeys { it !in current }.values.toList()
            return when {
                boarded.isNotEmpty() && alighted.isNotEmpty() ->
                    PassengerDeltaEvent.Exchanged(boarded, alighted, nowMs)
                boarded.isNotEmpty() -> PassengerDeltaEvent.Boarded(boarded, nowMs)
                alighted.isNotEmpty() -> PassengerDeltaEvent.Alighted(alighted, nowMs)
                else -> null
            }
        }
    }
}
