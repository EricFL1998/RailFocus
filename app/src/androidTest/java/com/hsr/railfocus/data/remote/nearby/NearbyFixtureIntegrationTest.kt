package com.hsr.railfocus.data.remote.nearby

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hsr.railfocus.BuildConfig
import com.hsr.railfocus.data.graph.RailGraph
import com.hsr.railfocus.data.local.RailDatabase
import com.hsr.railfocus.data.remote.BackendHttpClient
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Runs only on an explicitly configured debug, loopback-only disposable server.
 * No credentials in source, defaults, APK, logs or production endpoints. */
@RunWith(AndroidJUnit4::class)
class NearbyFixtureIntegrationTest {
    private fun <T> NearbyApiResult<T>.ok(): T {
        assertTrue("HTTP result was ${this::class.simpleName}", this is NearbyApiResult.Success)
        return (this as NearbyApiResult.Success<T>).data
    }
    private fun NearbyApiResult<*>.status(code: Int) {
        assertTrue(this is NearbyApiResult.Failure && statusCode == code)
    }

    @Test
    fun actualTypedHttpApiWithEncryptedTwoEndpointExchangeAndGroupLifecycle() = runBlocking {
        assumeTrue(BuildConfig.DEBUG && (BuildConfig.SYNC_BASE_URL.startsWith("http://127.0.0.1:") ||
            BuildConfig.SYNC_BASE_URL.startsWith("http://10.0.2.2:")))
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("nearbyHostToken").orEmpty()
        val guest = args.getString("nearbyGuestToken").orEmpty()
        assumeTrue(host.isNotBlank() && guest.isNotBlank())
        val api = NearbyRoomApi(BackendHttpClient())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = RailDatabase.getInstance(context)
        val graph = RailGraph(db.stationDataAccess(), db.edgeDataAccess(), db.edgeGeometryDataAccess())
        val route = requireNotNull(graph.findFastestPath("南京南", "江宁"))
        var roomCode: String? = null
        var secondCode: String? = null
        var paired = false
        try {
            var room = api.create(host, UUID.randomUUID().toString()).ok()
            roomCode = room.journeyCode
            val code = room.journeyCode
            room = api.select(host, code, room.revision, route,
                NearbyRoomPosition(currentSegmentIndex = 0, progressInSegment = 0.0)).ok()
            api.join(guest, code).status(403)
            val hc = api.challenge(host, "host", code).ok()
            val gc = api.challenge(guest, "guest").ok()
            // Deliberately refuse any external/real account even with incorrect args.
            assertEquals(10001L, hc.uid); assertEquals(10002L, gc.uid)
            val hostToGuest = Channel<Pair<Int, ByteArray>>(4)
            val guestToHost = Channel<Pair<Int, ByteArray>>(4)
            val (he, ge) = coroutineScope {
                val h = async {
                    NearbyWire.handshake(NearbyRole.HOST, NearbyWire.parseHex(hc.token, 32),
                        { t, bytes -> hostToGuest.send(t to bytes.copyOf()) },
                        { expected -> guestToHost.receive().let { (t, bytes) -> require(t == expected); bytes } })
                }
                val g = async {
                    NearbyWire.handshake(NearbyRole.GUEST, NearbyWire.parseHex(gc.token, 32),
                        { t, bytes -> guestToHost.send(t to bytes.copyOf()) },
                        { expected -> hostToGuest.receive().let { (t, bytes) -> require(t == expected); bytes } })
                }
                h.await() to g.await()
            }
            assertEquals(he.comparisonCode, ge.comparisonCode)
            assertTrue(he.peerToken == gc.token && ge.peerToken == hc.token)
            assertEquals(10002L, api.preview(host, hc.token, he.peerToken).ok().peer.uid)
            assertEquals(10001L, api.preview(guest, gc.token, ge.peerToken).ok().peer.uid)
            assertTrue(api.confirm(host, hc.token, he.peerToken, he.proof).ok().isPending)
            assertTrue(api.confirm(guest, gc.token, ge.peerToken, ge.proof).ok().isMatched)
            paired = true
            room = requireNotNull(api.confirm(host, hc.token, he.peerToken, he.proof).ok().room)
            assertEquals(2, room.memberCount)
            api.start(host, code, room.revision).status(409)
            room = api.seat(host, code, room.revision, 10001, "5", "02A").ok()
            api.seat(guest, code, room.revision, 10002, "5", "02B").status(403)
            api.seat(host, code, room.revision, 10002, "05", "2A").status(409)
            room = api.seat(host, code, room.revision, 10002, "5", "02B").ok()
            room = api.ready(host, code, room.revision, true).ok()
            room = api.ready(guest, code, room.revision, true).ok()
            room = api.start(host, code, room.revision).ok()
            assertEquals(room.serverTimeMs + 3000, room.startAtMs)
            assertEquals(room.startAtMs, api.state(guest, code).ok().startAtMs)
            assertEquals(NearbyApiResult.Unchanged, api.state(guest, code, room.revision))
            assertTrue(api.friends(host).ok().any { it.uid == 10002L && it.canInvite })
            var second = api.create(host, UUID.randomUUID().toString()).ok()
            secondCode = second.journeyCode
            second = api.select(host, second.journeyCode, second.revision, route,
                NearbyRoomPosition(currentSegmentIndex = 0, progressInSegment = 0.0)).ok()
            api.invite(host, second.journeyCode, 10002).ok()
            val invite = api.invitations(guest).ok().single { it.uid == 10001L }
            second = api.acceptInvitation(guest, invite.inviteId).ok()
            assertEquals(2, second.memberCount)
            api.kick(host, second.journeyCode, second.revision, 10002).ok()
            api.state(guest, second.journeyCode).status(404)
            api.remove(host, 10002).ok()
            paired = false
            assertFalse(api.friends(host).ok().any { it.uid == 10002L })
            assertFalse(api.friends(guest).ok().any { it.uid == 10001L })
            api.invite(host, second.journeyCode, 10002).status(404)
        } finally {
            if (paired) api.remove(host, 10002)
            secondCode?.let { api.close(host, it) }
            roomCode?.let { api.close(host, it) }
        }
    }
}
