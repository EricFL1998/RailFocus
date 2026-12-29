package com.hsr.railfocus.data.repository

import com.hsr.railfocus.data.remote.presence.PassengerSyncGateway
import com.hsr.railfocus.data.remote.presence.PresenceApiResult
import com.hsr.railfocus.data.remote.presence.PresenceSyncRequest
import com.hsr.railfocus.domain.model.AccountUser
import com.hsr.railfocus.domain.model.AuthState
import com.hsr.railfocus.domain.model.FocusType
import com.hsr.railfocus.domain.model.MatchScope
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerDeltaEvent
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.domain.model.PassengerSeatClass
import com.hsr.railfocus.domain.model.PassengerSyncState
import com.hsr.railfocus.domain.model.TrainRoomSnapshot
import com.hsr.railfocus.ui.components.SpiritAppearance
import com.hsr.railfocus.ui.components.SpiritBody
import com.hsr.railfocus.ui.components.SpiritHeadwear
import com.hsr.railfocus.util.appJson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PassengerSyncCoordinatorTest {

    private class FakeGateway : PassengerSyncGateway {
        val syncRequests = mutableListOf<Pair<String, PresenceSyncRequest>>()
        val alightedSessions = mutableListOf<String>()
        var nextSyncResult: (PresenceSyncRequest) -> PresenceApiResult<TrainRoomSnapshot> = { req ->
            PresenceApiResult.Success(
                TrainRoomSnapshot(
                    serverTimeMs = 1_000L,
                    nextPollSec = 45,
                    scope = MatchScope.SEGMENT,
                    scopeLabel = "南京南 → 镇江南",
                    totalCount = 2,
                    peerCount = 1,
                    segmentCount = 2,
                    nationwideCount = 10,
                    activityCounts = mapOf(PassengerActivity.CODE to 2),
                    peers = listOf(
                        PassengerPeer(req.sessionId, PassengerActivity.CODE, req.avatarSeed, "南京南", "上海虹桥", isSelf = true),
                        PassengerPeer("peer-1", PassengerActivity.CODE, 2, "南京南", "苏州北", isSelf = false),
                    ),
                ),
            )
        }

        override suspend fun sync(accessToken: String, request: PresenceSyncRequest): PresenceApiResult<TrainRoomSnapshot> {
            syncRequests += accessToken to request
            return nextSyncResult(request)
        }

        var finalCount: Int? = null

        override suspend fun alight(accessToken: String, sessionId: String): Int? {
            alightedSessions += sessionId
            return finalCount
        }
    }

    @Test
    fun `logged out users see the login prompt only when sharing is enabled`() = runTest {
        val gateway = FakeGateway()
        val authFlow = MutableStateFlow<AuthState>(AuthState.LoggedOut)
        val enabledFlow = MutableStateFlow(true)
        val coord = PassengerSyncCoordinator(
            gateway = gateway,
            authStateFlow = authFlow,
            accessTokenProvider = { null },
            syncEnabledFlow = enabledFlow,
            nowProvider = { 1000L },
            scope = backgroundScope,
        )

        coord.startSession("南京南", "上海虹桥", "南京南", "镇江南", "京沪高铁", FocusType.DEFAULT_LIST.first())
        runCurrent()

        assertEquals(PassengerSyncState.RequiresLogin, coord.syncState.value)
        enabledFlow.value = false
        runCurrent()
        coord.performSyncOnce("heartbeat")
        assertEquals(PassengerSyncState.Disabled, coord.syncState.value)
        assertTrue(gateway.syncRequests.isEmpty())
    }

    @Test
    fun `refresh and quick stop wait for the local setting and respect a saved opt-out`() = runTest {
        val gateway = FakeGateway()
        val enabled = MutableSharedFlow<Boolean>()
        val auth = AuthState.LoggedIn(AccountUser(id = "u1", uid = 10001, avatarSeed = 1))
        val coord = PassengerSyncCoordinator(
            gateway, MutableStateFlow(auth), { error("Should not request a token") }, enabled,
            { testScheduler.currentTime }, backgroundScope,
        )

        coord.startSession("南京南", "上海虹桥", null, null, null, null)
        coord.requestImmediateSync()
        runCurrent()
        assertEquals(PassengerSyncState.Connecting, coord.syncState.value)
        coord.stopSession()
        runCurrent()

        enabled.emit(false)
        coord.startSession("南京南", "上海虹桥", null, null, null, null)
        coord.requestImmediateSync()
        coord.stopSession()
        runCurrent()

        coord.startSession("南京南", "上海虹桥", null, null, null, null)
        runCurrent()
        assertEquals(PassengerSyncState.Disabled, coord.syncState.value)
        coord.requestImmediateSync()
        coord.performSyncOnce("heartbeat")
        coord.stopSession()
        runCurrent()
        assertTrue(gateway.syncRequests.isEmpty())
        assertTrue(gateway.alightedSessions.isEmpty())
    }

    @Test
    fun `turning sharing off during token refresh prevents retries and leaves once`() = runTest {
        val gateway = FakeGateway()
        val enabled = MutableStateFlow(true)
        val refreshed = CompletableDeferred<String>()
        val auth = AuthState.LoggedIn(AccountUser(id = "u1", uid = 10001, avatarSeed = 1))
        val coord = PassengerSyncCoordinator(
            gateway, MutableStateFlow(auth), { force -> if (force) refreshed.await() else "jwt" },
            enabled, { testScheduler.currentTime }, backgroundScope,
        )
        coord.startSession("南京南", "上海虹桥", null, null, null, null)
        runCurrent()
        val session = gateway.syncRequests.single().second.sessionId
        gateway.nextSyncResult = { PresenceApiResult.Unauthorized }
        coord.requestImmediateSync()
        runCurrent()
        assertEquals(2, gateway.syncRequests.size)

        enabled.value = false
        coord.requestImmediateSync()
        runCurrent()
        refreshed.complete("new-jwt")
        runCurrent()
        assertEquals(PassengerSyncState.Disabled, coord.syncState.value)
        advanceTimeBy(120_000)
        coord.stopSession()
        runCurrent()
        assertEquals(listOf("board", "heartbeat"), gateway.syncRequests.map { it.second.action })
        assertEquals(listOf(session), gateway.alightedSessions)
    }

    @Test
    fun boardAndHeartbeatSendOnlyTheLocallyMatchedCategory() = runTest {
        val gateway = FakeGateway()
        val coord = PassengerSyncCoordinator(
            gateway, MutableStateFlow(AuthState.LoggedIn(AccountUser(id = "u1", avatarSeed = 1))),
            { "jwt" }, MutableStateFlow(true), { testScheduler.currentTime }, backgroundScope,
        )
        for ((name, activity) in listOf("睡前看书" to PassengerActivity.READ, "个人计划" to PassengerActivity.OTHER)) {
            val type = FocusType.DEFAULT_LIST.first().copy(displayName = name)
            coord.startSession("南京南", "上海虹桥", "南京南", "镇江南", "京沪高铁", type)
            runCurrent()
            coord.performSyncOnce("heartbeat")
            assertEquals(listOf("board", "heartbeat"), gateway.syncRequests.map { it.second.action })
            for ((_, request) in gateway.syncRequests) {
                val json = appJson.encodeToString(request)
                assertFalse(json.contains(name))
                val fields = appJson.parseToJsonElement(json).jsonObject
                assertEquals(activity.code, fields.getValue("activityCode").jsonPrimitive.content)
                assertFalse("focusName" in fields)
                assertFalse("bubble" in fields)
            }
            coord.stopSession()
            runCurrent()
            gateway.syncRequests.clear()
        }
    }

    @Test
    fun `logged in user boards with packed modular avatarSeed and alights cleanly`() = runTest {
        val customSeed = SpiritAppearance(SpiritBody.AMBER, SpiritHeadwear.CROWN).encodeSeed()
        val gateway = FakeGateway()
        val authFlow = MutableStateFlow<AuthState>(
            AuthState.LoggedIn(AccountUser(id = "u1", uid = 10001, nickname = "列车长", avatarSeed = customSeed)),
        )
        val enabledFlow = MutableStateFlow(true)
        val coord = PassengerSyncCoordinator(
            gateway = gateway,
            authStateFlow = authFlow,
            accessTokenProvider = { "jwt-token-1" },
            syncEnabledFlow = enabledFlow,
            nowProvider = { 2000L },
            scope = backgroundScope,
        )

        coord.startSession("南京南", "上海虹桥", "南京南", "镇江南", "京沪高铁", FocusType.DEFAULT_LIST.first())
        runCurrent()

        assertEquals(1, gateway.syncRequests.size)
        val (token, req) = gateway.syncRequests.first()
        assertEquals("jwt-token-1", token)
        assertEquals("board", req.action)
        assertEquals("南京南->镇江南", req.segmentKey)
        assertEquals(customSeed, req.avatarSeed)
        assertEquals("code", req.activityCode)

        val state = coord.syncState.value
        assertTrue(state is PassengerSyncState.Active)
        assertEquals(2, (state as PassengerSyncState.Active).snapshot.totalCount)

        coord.stopSession()
        runCurrent()
        assertEquals(listOf(req.sessionId), gateway.alightedSessions)
    }

    @Test
    fun `unauthorized response triggers forced token refresh retry once`() = runTest {
        val gateway = FakeGateway()
        var attempts = 0
        gateway.nextSyncResult = { req ->
            attempts += 1
            if (attempts == 1) {
                PresenceApiResult.Unauthorized
            } else {
                PresenceApiResult.Success(
                    TrainRoomSnapshot(
                        serverTimeMs = 3_000L,
                        nextPollSec = 45,
                        scope = MatchScope.NATIONWIDE,
                        scopeLabel = "全国在线高铁",
                        totalCount = 1,
                        peerCount = 0,
                        segmentCount = 1,
                        nationwideCount = 1,
                        activityCounts = mapOf(PassengerActivity.LEARN to 1),
                        peers = listOf(PassengerPeer(req.sessionId, PassengerActivity.LEARN, req.avatarSeed, "北京南", "天津", isSelf = true)),
                    ),
                )
            }
        }
        val authFlow = MutableStateFlow<AuthState>(
            AuthState.LoggedIn(AccountUser(id = "u1", uid = 10001, avatarSeed = 1)),
        )
        val refreshFlags = mutableListOf<Boolean>()
        val coord = PassengerSyncCoordinator(
            gateway = gateway,
            authStateFlow = authFlow,
            accessTokenProvider = { force ->
                refreshFlags += force
                if (force) "fresh-jwt" else "expired-jwt"
            },
            syncEnabledFlow = MutableStateFlow(true),
            nowProvider = { 3000L },
            scope = backgroundScope,
        )

        coord.startSession("北京南", "天津", "北京南", "天津", "京津城际", FocusType.DEFAULT_LIST[1])
        runCurrent()

        assertEquals(listOf(false, true), refreshFlags)
        assertEquals("fresh-jwt", gateway.syncRequests.last().first)
        assertTrue(coord.syncState.value is PassengerSyncState.Active)
    }

    @Test
    fun `live updates count other classes and handle simultaneous exchange`() = runTest {
        val gateway = FakeGateway()
        val auth = AuthState.LoggedIn(AccountUser(id = "u1", uid = 10001, nickname = "旅客", avatarSeed = 2))
        val coord = PassengerSyncCoordinator(
            gateway, MutableStateFlow(auth), { "jwt" }, MutableStateFlow(true),
            { testScheduler.currentTime }, backgroundScope,
        )
        val original = gateway.nextSyncResult
        gateway.nextSyncResult = { req ->
            val sample = (original(req) as PresenceApiResult.Success).data
            val revision = req.waitRevision + 1
            val peers = sample.peers.map {
                it.copy(
                    seatClass = PassengerSeatClass.FIRST,
                    sessionId = if (!it.isSelf && revision >= 3) "new" else it.sessionId,
                )
            }
            PresenceApiResult.Success(
                sample.copy(totalCount = if (revision == 2L) 45 else 44, peers = peers, revision = revision),
            )
        }
        coord.startSession("南京南", "上海虹桥", null, null, null, null, PassengerSeatClass.FIRST)
        runCurrent()
        val watch = backgroundScope.launch { coord.watchCarriage() }
        runCurrent()
        val otherClass = coord.syncState.value as PassengerSyncState.Active
        assertEquals(45, otherClass.snapshot.totalCount)
        assertEquals(null, otherClass.latestDelta)
        assertEquals(1L, gateway.syncRequests.last().second.waitRevision)
        advanceTimeBy(1_200)
        runCurrent()
        val exchange = coord.syncState.value as PassengerSyncState.Active
        assertEquals(44, exchange.snapshot.totalCount)
        assertTrue(gateway.syncRequests.all { it.second.seatClass == "first" })
        val delta = exchange.latestDelta as PassengerDeltaEvent.Exchanged
        assertEquals("new", delta.boarded.single().sessionId)
        assertEquals("peer-1", delta.alighted.single().sessionId)
        watch.cancel()
        coord.stopSession()
        runCurrent()
        assertEquals(1, gateway.alightedSessions.size)
    }

    @Test
    fun `completion prefers the alight count and never uses the current train total`() = runTest {
        val gateway = FakeGateway()
        val auth = AuthState.LoggedIn(AccountUser(id = "u1", uid = 10001, avatarSeed = 1))
        val coord = PassengerSyncCoordinator(
            gateway, MutableStateFlow(auth), { "jwt" }, MutableStateFlow(true),
            { testScheduler.currentTime }, backgroundScope,
        )
        val original = gateway.nextSyncResult
        fun trip(last: Int?, receipt: Int?): Int? {
            gateway.nextSyncResult = { request ->
                val sample = (original(request) as PresenceApiResult.Success).data
                PresenceApiResult.Success(sample.copy(totalCount = 8, journeyPeerCount = last))
            }
            gateway.finalCount = receipt
            coord.startSession("南京南", "上海虹桥", null, null, null, null)
            runCurrent()
            var companions: Int? = null
            coord.stopSession {
                assertEquals(listOf(2), it.avatarSeeds)
                companions = it.count
            }
            runCurrent()
            return companions
        }
        assertEquals(15, trip(13, 15))
        assertEquals(10, trip(10, null))
        assertEquals(null, trip(null, null))
        assertEquals(null, trip(0, 0))
    }

    @Test
    fun `computeDelta reports boarded and alighted peers accurately`() {
        val peerA = PassengerPeer("a", PassengerActivity.CODE, 0, "南京南", "上海虹桥", isSelf = false)
        val peerB = PassengerPeer("b", PassengerActivity.LEARN, 1, "南京南", "苏州北", isSelf = false)
        val peerC = PassengerPeer("c", PassengerActivity.READ, 2, "南京南", "无锡东", isSelf = false)

        val boarded = PassengerSyncCoordinator.computeDelta(
            mapOf("a" to peerA),
            mapOf("a" to peerA, "b" to peerB, "c" to peerC),
            100L,
        )
        assertEquals(PassengerDeltaEvent.Boarded(listOf(peerB, peerC), 100L), boarded)

        val alighted = PassengerSyncCoordinator.computeDelta(
            mapOf("a" to peerA, "b" to peerB),
            mapOf("a" to peerA),
            200L,
        )
        assertEquals(PassengerDeltaEvent.Alighted(listOf(peerB), 200L), alighted)

        val unchanged = PassengerSyncCoordinator.computeDelta(
            mapOf("a" to peerA),
            mapOf("a" to peerA),
            300L,
        )
        assertEquals(null, unchanged)
    }
}
