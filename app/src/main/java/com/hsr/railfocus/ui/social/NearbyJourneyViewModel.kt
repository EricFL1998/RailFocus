package com.hsr.railfocus.ui.social

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hsr.railfocus.data.remote.nearby.*
import com.hsr.railfocus.data.repository.AuthRepository
import com.hsr.railfocus.data.repository.FocusTypeRepository
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.PathResult
import com.hsr.railfocus.domain.service.DestinationOption
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject

data class NearbyConsent(val preview: NearbyPreview, val code: String, val waiting: Boolean = false)
data class NearbyJourneyState(
    val uid: Long? = null,
    val enabled: Boolean = false,
    val advertising: Boolean = false,
    val consent: NearbyConsent? = null,
    val room: NearbyRoomSnapshot? = null,
    val friends: List<NearbyFriend> = emptyList(),
    val invitations: List<NearbyInvitation> = emptyList(),
    val localMode: FocusType? = null,
    val busy: Boolean = false,
    val notice: String? = null,
    val serverOffsetMs: Long = 0,
) {
    val inGroup: Boolean get() = room?.let { it.memberCount > 1 || !it.isHost } == true
    val self: NearbyRoomMember? get() = room?.members?.firstOrNull { it.uid == uid }
}

data class GroupDeparture(val destination: DestinationOption, val mode: FocusType,
                          val seat: String, val carriage: String, val localStartAtMs: Long,
                          val journeyId: String, val room: NearbyRoomSnapshot)

/** Foreground, opt-in discovery scoped to the real Home and SeatSelect pages.
 * Anonymous presence remains a separate service. BLE credentials live only in
 * a cancellable coroutine, never in UI/persistence; all mutations are CAS. */
@HiltViewModel
class NearbyJourneyViewModel @Inject constructor(
    @param:ApplicationContext context: Context,
    private val auth: AuthRepository,
    private val api: NearbyRoomApi,
    private val focusTypes: FocusTypeRepository,
) : ViewModel() {
    private val prefs = context.getSharedPreferences("nearby_optin", Context.MODE_PRIVATE)
    private val ble = NearbyBleTransport(context)
    private val _state = MutableStateFlow(NearbyJourneyState())
    val state = _state.asStateFlow()
    private var discovery: Job? = null
    private var roomPoll: Job? = null
    private var inboxPoll: Job? = null
    private var recovery: Job? = null
    private var recoverRoomCode: String? = null
    private var consentAnswer: CompletableDeferred<Boolean>? = null
    private var foreground = false
    private var role: NearbyRole? = null
    private var destination: DestinationOption? = null
    private var hostJourneyId: String? = null
    private var departedCode: String? = null
    private var guestJourneyId: String? = null
    private var suppressDiscoveryUntil = 0L
    private var discoveryEpoch = 0L
    private val mutations = Mutex()

    init {
        viewModelScope.launch {
            auth.authState.collect { authState ->
                val uid = (authState as? AuthState.LoggedIn)?.user?.uid?.takeIf { it > 0 }
                if (uid != _state.value.uid) {
                    discovery?.cancel()
                    consentAnswer?.cancel()
                    roomPoll?.cancel()
                    inboxPoll?.cancel()
                    recovery?.cancel()
                    recoverRoomCode = uid?.let { prefs.getString("room_$it", null) }
                    hostJourneyId = uid?.let { prefs.getString("host_plan_$it", null) }
                    guestJourneyId = uid?.let { prefs.getString("guest_plan_$it", null) }
                    departedCode = uid?.let { prefs.getString("departed_$it", null) }
                    _state.value = NearbyJourneyState(uid = uid,
                        enabled = uid != null && prefs.getBoolean("enabled_$uid", false))
                    restart()
                }
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        val uid = _state.value.uid ?: return
        if (enabled && !(ble.hasRequiredPermissions(NearbyRole.HOST) &&
                    ble.hasRequiredPermissions(NearbyRole.GUEST))) {
            notify("需要附近设备权限"); return
        }
        prefs.edit().putBoolean("enabled_$uid", enabled).apply()
        _state.update { it.copy(enabled = enabled, notice = null) }
        restart()
    }

    fun configure(isForeground: Boolean, newRole: NearbyRole?, newDestination: DestinationOption?) {
        val validDestination = newDestination?.takeIf { !it.isJustGo &&
            it.pathStations.size >= 2 && it.pathEdges.size == it.pathStations.size - 1 }
        if (foreground == isForeground && role == newRole && destination == validDestination) return
        val wasHost = role == NearbyRole.HOST
        foreground = isForeground
        role = newRole
        destination = validDestination
        // Leaving ordinary planning closes only our unused one-member room.
        // A real group stays until an explicit leave/kick/start action.
        if (isForeground && wasHost && newRole != NearbyRole.HOST && !_state.value.inGroup &&
            _state.value.room?.isStarted != true) {
            val old = _state.value.room?.takeIf { it.isHost }
            if (old != null) closeUnused(old)
        }
        restart()
    }

    private fun restart() {
        val epoch = ++discoveryEpoch
        discovery?.cancel()
        consentAnswer?.cancel()
        _state.update { it.copy(consent = null, advertising = false) }
        roomPoll?.cancel()
        inboxPoll?.cancel()
        recovery?.cancel()
        if (!foreground || _state.value.uid == null) return
        val recover = recoverRoomCode
        if (recover != null && _state.value.room == null) {
            recovery = viewModelScope.launch {
                val result = authenticated { api.state(it, recover) }
                if (result is NearbyApiResult.Success) {
                    val uid = _state.value.uid
                    val modeId = uid?.let { prefs.getString("mode_$it", null) }
                    val mode = if (modeId == null) null else withTimeoutOrNull(2_000) {
                        focusTypes.getFocusTypesFlow().first { it.isNotEmpty() }.firstOrNull { it.id == modeId }
                    }
                    _state.update { it.copy(localMode = mode) }
                    recoverRoomCode = null
                    publish(result.data)
                } else if (result is NearbyApiResult.Failure && result.statusCode == 404) {
                    clearPersistedRoom()
                } else {
                    // Continue normal local focus if cloud recovery is unavailable.
                    // The stored reference is retained for the next app opening.
                    recoverRoomCode = null
                }
                recovery = null
                restart()
            }
            return
        }
        val currentRole = role
        if (_state.value.room != null) pollRoom()
        if (currentRole != null) {
            inboxPoll = viewModelScope.launch {
                while (isActive) {
                    refreshLists(silent = true)
                    delay(12_000)
                }
            }
        }
        if (currentRole == null || !_state.value.enabled) return
        if (!ble.hasRequiredPermissions(currentRole)) {
            notify("附近设备权限未开启"); return
        }
        if (currentRole == NearbyRole.HOST && destination == null && _state.value.room == null) return
        if (_state.value.room?.isStarted == true || _state.value.room?.isHost == false) return
        discovery = viewModelScope.launch {
            val currentDest = destination
            if (currentRole == NearbyRole.HOST && !prepareHost(currentDest)) return@launch
            while (isActive && foreground && _state.value.enabled) {
                val cooldown = suppressDiscoveryUntil - SystemClock.elapsedRealtime()
                if (cooldown > 0L) delay(cooldown)
                if (!ble.isAvailable(currentRole)) {
                    notify("附近设备暂不可用")
                    delay(8_000)
                    continue
                }
                val room = _state.value.room
                if (room?.isStarted == true || (room?.memberCount ?: 0) >= 5) break
                if (currentRole == NearbyRole.GUEST && room != null) break
                try {
                    discoverOne(currentRole, room?.journeyCode, epoch)
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    // Hardware/OS unavailable does not interrupt the normal focus flow.
                    _state.update { it.copy(advertising = false, notice = "附近设备暂不可用") }
                    delay(3_000)
                }
                delay(900)
            }
        }
    }

    private suspend fun <T> authenticated(block: suspend (String) -> NearbyApiResult<T>): NearbyApiResult<T> {
        val token = auth.getValidAccessToken(false) ?: return NearbyApiResult.Unauthorized
        val first = block(token)
        if (first != NearbyApiResult.Unauthorized) return first
        val refreshed = auth.getValidAccessToken(true) ?: return NearbyApiResult.Unauthorized
        return block(refreshed)
    }

    private suspend fun prepareHost(dest: DestinationOption?): Boolean {
        val existing = _state.value.room
        if (existing != null && existing.isHost && existing.hasSelectedRoute) return true
        if (dest == null) return false
        val id = hostJourneyId ?: UUID.randomUUID().toString().also { hostJourneyId = it }
        val created = authenticated { api.create(it, id) }.successOrNull() ?: return false
        publish(created)
        val route = PathResult(dest.pathStations, dest.travelTimeMinutes, dest.distance, dest.pathEdges)
        val selected = authenticated { api.select(it, created.journeyCode, created.revision, route,
            NearbyRoomPosition(currentSegmentIndex = 0, progressInSegment = 0.0)) }
        val selectedRoom = selected.successOrNull()
        if (selectedRoom == null) {
            closeUnused(created)
            return false
        }
        publish(selectedRoom)
        pollRoom()
        return true
    }

    private suspend fun discoverOne(role: NearbyRole, code: String?, epoch: Long) {
        val wireRole = if (role == NearbyRole.HOST) "host" else "guest"
        val challengeResult = authenticated { api.challenge(it, wireRole, if (role == NearbyRole.HOST) code else null) }
        val challenge = challengeResult.successOrNull() ?: run {
            if (challengeResult is NearbyApiResult.RateLimited) delay(challengeResult.retryAfterSec.coerceIn(1L, 60L) * 1000)
            else delay(3_000)
            return
        }
        val deadline = SystemClock.elapsedRealtime() + 118_000L
        var matched = false
        try {
            _state.update { it.copy(advertising = true, notice = null) }
            val exchange = try { ble.exchange(role, challenge.token) }
            catch (timeout: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                return
            }
            val preview = authenticated { api.preview(it, challenge.token, exchange.peerToken) }.successOrNull()
                ?: return
            if (preview.peer.uid == _state.value.uid || preview.memberCount >= preview.capacity) return
            val answer = CompletableDeferred<Boolean>()
            consentAnswer = answer
            _state.update { it.copy(advertising = false, consent = NearbyConsent(preview, exchange.comparisonCode)) }
            val accepted = withTimeoutOrNull((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1L)) { answer.await() } == true
            if (!accepted) return
            _state.update { it.copy(consent = it.consent?.copy(waiting = true)) }
            // Identical confirmation is replayed only while waiting for the other
            // authenticated user, never a new invitation or implicit approval.
            while (isActiveInScope() && SystemClock.elapsedRealtime() < deadline) {
                when (val result = authenticated { api.confirm(it, challenge.token, exchange.peerToken, exchange.proof) }) {
                    is NearbyApiResult.Success -> {
                        val room = result.data.room
                        if (result.data.isMatched && room != null) {
                            matched = true
                            publish(room)
                            pollRoom()
                            refreshLists(silent = true)
                            return
                        }
                        if (!result.data.isPending) return
                    }
                    is NearbyApiResult.RateLimited -> {
                        delay(result.retryAfterSec.coerceIn(1L, 60L) * 1000); continue
                    }
                    is NearbyApiResult.Failure -> if (result.statusCode?.let { it in 400..499 } == true) return
                    NearbyApiResult.Unauthorized -> return
                    NearbyApiResult.Unchanged -> Unit
                }
                delay(1_050)
            }
        } finally {
            if (discoveryEpoch == epoch) {
                consentAnswer = null
                _state.update { it.copy(consent = null, advertising = false) }
            }
            if (!matched) withContext(NonCancellable) {
                withTimeoutOrNull(3_000) { authenticated { api.cancel(it, challenge.token) } }
            }
        }
    }

    private suspend fun isActiveInScope() = currentCoroutineContext().isActive
    fun answerConsent(accepted: Boolean) { consentAnswer?.complete(accepted) }
    fun cancelConsent() {
        // Also release BLE/token when the local user cancels after saying yes.
        suppressDiscoveryUntil = SystemClock.elapsedRealtime() + 15_000L
        consentAnswer?.complete(false)
        discovery?.cancel()
        restart()
    }

    private fun publish(room: NearbyRoomSnapshot) {
        val now = System.currentTimeMillis()
        _state.update { old ->
            val current = old.room
            if (current?.journeyCode == room.journeyCode && current.revision > room.revision) old
            else old.copy(room = room, serverOffsetMs = room.serverTimeMs - now)
        }
        val actual = _state.value
        if (actual.inGroup && actual.uid != null && actual.room?.journeyCode == room.journeyCode) {
            val id = actual.uid
            prefs.edit().putString("room_$id", room.journeyCode)
                .putString("host_plan_$id", hostJourneyId)
                .putString("guest_plan_$id", guestJourneyId)
                .putString("mode_$id", actual.localMode?.id).apply()
        }
    }

    private fun clearPersistedRoom() {
        recoverRoomCode = null
        _state.value.uid?.let { id ->
            prefs.edit().remove("room_$id").remove("host_plan_$id").remove("guest_plan_$id")
                .remove("mode_$id").remove("departed_$id").apply()
        }
    }

    private fun pollRoom() {
        roomPoll?.cancel()
        if (!foreground) return
        val code = _state.value.room?.journeyCode ?: return
        roomPoll = viewModelScope.launch {
            while (isActive && foreground && _state.value.room?.journeyCode == code) {
                val revision = _state.value.room?.revision ?: 0L
                when (val result = authenticated { api.state(it, code, revision) }) {
                    is NearbyApiResult.Success -> publish(result.data)
                    NearbyApiResult.Unchanged -> Unit
                    is NearbyApiResult.Failure -> {
                        if (result.statusCode == 404) {
                            clearPersistedRoom()
                            _state.update { it.copy(room = null, localMode = null, notice = "同行已结束") }
                            break
                        }
                        delay(2_000)
                    }
                    is NearbyApiResult.RateLimited -> delay(result.retryAfterSec.coerceIn(1L, 60L) * 1000)
                    NearbyApiResult.Unauthorized -> break
                }
            }
        }
    }

    private fun <T : Any> NearbyApiResult<T>.successOrNull(): T? = (this as? NearbyApiResult.Success<T>)?.data
    private fun notify(message: String?) { _state.update { it.copy(notice = message) } }
    fun clearNotice() = notify(null)

    private fun roomMutation(block: suspend (String, NearbyRoomSnapshot) -> NearbyApiResult<NearbyRoomSnapshot>) {
        viewModelScope.launch {
            mutations.withLock {
                val current = _state.value.room ?: return@withLock
                if (current.isStarted) return@withLock
                _state.update { it.copy(busy = true, notice = null) }
                try {
                    when (val result = authenticated { block(it, current) }) {
                        is NearbyApiResult.Success -> publish(result.data)
                        is NearbyApiResult.Failure -> {
                            if (result.statusCode == 409) {
                                authenticated { api.state(it, current.journeyCode) }.successOrNull()?.let(::publish)
                                notify(if (result.code == "seat_conflict") "座位已被占用" else "同行已更新，请重试")
                            } else notify("操作暂未完成")
                        }
                        else -> notify("暂无法连接，请重试")
                    }
                } finally { _state.update { it.copy(busy = false) } }
            }
        }
    }

    fun assign(uid: Long, carriage: String, seat: String) = roomMutation { token, room ->
        api.seat(token, room.journeyCode, room.revision, uid, carriage, seat)
    }
    fun selectMode(mode: FocusType) {
        if (_state.value.self?.ready == true || _state.value.room?.isStarted == true) return
        _state.update { it.copy(localMode = mode) }
        _state.value.uid?.let { prefs.edit().putString("mode_$it", mode.id).apply() }
    }
    fun toggleReady() {
        val state = _state.value
        val self = state.self ?: return
        if (!self.ready && (!self.hasSeat || state.localMode == null)) return
        roomMutation { token, room -> api.ready(token, room.journeyCode, room.revision, !self.ready) }
    }
    fun start() {
        if (_state.value.room?.let { it.isHost && it.canStartGroup } != true ||
            _state.value.localMode == null) return
        roomMutation { token, room -> api.start(token, room.journeyCode, room.revision) }
    }
    fun kick(uid: Long) = roomMutation { token, room -> api.kick(token, room.journeyCode, room.revision, uid) }

    private fun closeUnused(room: NearbyRoomSnapshot) {
        if (_state.value.room?.journeyCode == room.journeyCode) clearPersistedRoom()
        _state.update { if (it.room?.journeyCode == room.journeyCode) it.copy(room = null, localMode = null) else it }
        hostJourneyId = null
        viewModelScope.launch { authenticated { api.close(it, room.journeyCode) } }
    }
    fun leave() {
        val room = _state.value.room ?: return
        discovery?.cancel()
        roomPoll?.cancel()
        viewModelScope.launch {
            val result = authenticated { if (room.isHost) api.close(it, room.journeyCode) else api.leave(it, room.journeyCode) }
            if (result is NearbyApiResult.Success || (result is NearbyApiResult.Failure && result.statusCode == 404)) {
                clearPersistedRoom()
                _state.update { it.copy(room = null, localMode = null, busy = false) }
                hostJourneyId = null; guestJourneyId = null; departedCode = null
            } else {
                notify("暂未退出，请重试")
                pollRoom()
            }
        }
    }

    fun finishLocalSession() {
        // Private timer/records are independent. The server retains started rooms.
        roomPoll?.cancel()
        clearPersistedRoom()
        _state.update { it.copy(room = null, localMode = null) }
        hostJourneyId = null; guestJourneyId = null; departedCode = null
    }

    fun shouldEnterPlanning(): Boolean = _state.value.room?.let { !it.isStarted || departedCode != it.journeyCode } == true

    fun departure(): GroupDeparture? {
        val state = _state.value
        val room = state.room ?: return null
        val start = room.startAtMs ?: return null
        val route = room.route ?: return null
        val self = state.self ?: return null
        val mode = state.localMode ?: return null
        if (!room.isStarted || !self.hasSeat || departedCode == room.journeyCode || route.path.isEmpty()) return null
        val local = start - state.serverOffsetMs
        val now = System.currentTimeMillis()
        if (now + 50L < local) return null
        if (now >= local + route.totalDurationMin * 60_000L) {
            finishLocalSession()
            notify("本次同行已结束")
            return null
        }
        departedCode = room.journeyCode
        val id = if (room.isHost) hostJourneyId ?: UUID.randomUUID().toString().also { hostJourneyId = it }
            else guestJourneyId ?: UUID.randomUUID().toString().also { guestJourneyId = it }
        state.uid?.let { uid -> prefs.edit().putString("departed_$uid", room.journeyCode)
            .putString("host_plan_$uid", hostJourneyId).putString("guest_plan_$uid", guestJourneyId).apply() }
        return GroupDeparture(DestinationOption(route.path.last(), route.totalDurationMin, route.totalDistanceKm, 0.0,
            route.edges, route.path), mode, self.seatNumber!!, self.carriageNumber!!, local, id, room)
    }

    fun refreshFriends() { viewModelScope.launch { refreshLists() } }
    fun prepareForInvites() {
        if (role == NearbyRole.HOST && _state.value.room == null) {
            viewModelScope.launch { prepareHost(destination) }
        }
    }
    private suspend fun refreshLists(silent: Boolean = false) {
        val friends = authenticated { api.friends(it) }.successOrNull()
        val invitations = authenticated { api.invitations(it) }.successOrNull()
        _state.update { it.copy(friends = friends ?: it.friends, invitations = invitations ?: it.invitations) }
        if (!silent && friends == null) notify("暂无法连接同行列表")
    }
    fun removeFriend(uid: Long) {
        viewModelScope.launch {
            val result = authenticated { api.remove(it, uid) }
            if (result is NearbyApiResult.Success) refreshLists()
            else notify("暂未删除，请重试")
        }
    }
    fun inviteFriend(uid: Long) {
        val room = _state.value.room?.takeIf { it.isHost && !it.isStarted && it.memberCount < 5 } ?: return
        if (_state.value.friends.none { it.uid == uid && it.canInvite }) return
        viewModelScope.launch {
            val result = authenticated { api.invite(it, room.journeyCode, uid) }
            if (result is NearbyApiResult.Success) notify("已邀请")
            else notify("邀请未送达，请重试")
        }
    }
    fun respond(inviteId: String, accepted: Boolean) {
        if (_state.value.room != null && accepted) return
        viewModelScope.launch {
            if (accepted) {
                discovery?.cancel()
                consentAnswer?.cancel()
                val room = authenticated { api.acceptInvitation(it, inviteId) }.successOrNull()
                if (room != null) { discovery?.cancel(); publish(room); pollRoom() }
                else { notify("邀请已失效或暂不可用"); restart() }
            } else {
                val result = authenticated { api.declineInvitation(it, inviteId) }
                if (result !is NearbyApiResult.Success) notify("暂未拒绝，请重试")
            }
            refreshLists(silent = true)
        }
    }

    override fun onCleared() {
        discovery?.cancel(); roomPoll?.cancel(); inboxPoll?.cancel(); recovery?.cancel(); consentAnswer?.cancel()
        super.onCleared()
    }
}
