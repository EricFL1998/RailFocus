package com.hsr.railfocus.data.remote.presence

import com.hsr.railfocus.data.remote.BackendHttpClient
import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerSeatClass
import com.hsr.railfocus.util.appJson
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassengerSyncApiTest {
    private val http = mockk<BackendHttpClient>()
    private val api = PassengerSyncApi(http)
    private val request = PresenceSyncRequest(
        action = "watch", sessionId = "self", segmentKey = "A->B", lineKey = "L",
        startStationId = "A", endStationId = "B", activityCode = "code", avatarSeed = 4,
        seatClass = "first", waitRevision = 8,
    )

    private fun pages(lastRevision: Long): List<PresenceSyncRequest> {
        val calls = mutableListOf<PresenceSyncRequest>()
        coEvery { http.request(any(), any(), any(), any(), any(), any()) } coAnswers {
            val req = appJson.decodeFromString<PresenceSyncRequest>(arg<String>(2))
            calls += req
            val first = req.peerCursor.isEmpty()
            val peers = (if (first) 0..23 else 24..40).joinToString(",") {
                val id = if (it == 0) "self" else "peer-$it"
                """{"sessionId":"$id","seatClass":"first","activityCode":"read","isSelf":${it == 0}}"""
            }
            BackendHttpClient.HttpResponse(
                200,
                """{"seatClass":"first","coachCount":41,"totalCount":45,"journeyPeerCount":59,"revision":${if (first) 9 else lastRevision},
                    "peers":[$peers],"nextPeerCursor":"${if (first) "peer-23" else ""}"}""",
            )
        }
        return calls
    }

    @Test
    fun wholeCoachIsFetchedWithoutLosingTrainTotal() = runTest {
        val calls = pages(9)
        val result = api.sync("token", request) as PresenceApiResult.Success
        assertEquals(45, result.data.totalCount)
        assertEquals(59, result.data.journeyPeerCount)
        assertEquals(41, result.data.peers.size)
        assertTrue(result.data.peers.first().isSelf)
        assertEquals(PassengerActivity.READ, result.data.peers.last().activity)
        assertTrue(result.data.peers.all { it.seatClass == PassengerSeatClass.FIRST })
        assertEquals(listOf("", "peer-23"), calls.map { it.peerCursor })
        assertEquals(listOf(8L, 0L), calls.map { it.waitRevision })
    }

    @Test
    fun alightReadsTheFinalCountAndAcceptsOldReceipts() = runTest {
        coEvery { http.request(any(), any(), any(), any(), any(), any()) } returnsMany listOf(
            BackendHttpClient.HttpResponse(200, """{"ok":true,"journeyPeerCount":72}"""),
            BackendHttpClient.HttpResponse(200, """{"ok":true}"""),
            BackendHttpClient.HttpResponse(200, """{"ok":true,"journeyPeerCount":0}"""),
        )
        assertEquals(72, api.alight("token", "self"))
        assertEquals(null, api.alight("token", "self"))
        assertEquals(0, api.alight("token", "self"))
    }

    @Test
    fun peerLabelsUseOnlyKnownActivityCodesAndIgnoreFreeText() = runTest {
        coEvery { http.request(any(), any(), any(), any(), any(), any()) } returns BackendHttpClient.HttpResponse(
            200,
            """{"seatClass":"first","coachCount":5,"peers":[
                {"sessionId":"self","seatClass":"first","isSelf":true,"activityCode":"code"},
                {"sessionId":"a","seatClass":"first","activityCode":"read","focusName":"睡前看书"},
                {"sessionId":"b","seatClass":"first","activityCode":"draw","focusName":"学习"},
                {"sessionId":"c","seatClass":"first","activityCode":"unknown","bubble":{"payload":"自定义文字"}},
                {"sessionId":"d","seatClass":"first","focusName":"阅读"}
            ]}""",
        )
        val result = api.sync("token", request) as PresenceApiResult.Success
        assertEquals(
            listOf("编程", "阅读", "画画", "其他", "其他"),
            result.data.peers.map { it.activity.label },
        )
    }

    @Test
    fun changingRosterBetweenPagesNeverPublishesPartialSnapshot() = runTest {
        pages(10)
        assertEquals(PresenceApiResult.Failure("snapshot_changed"), api.sync("token", request))
    }

    @Test
    fun quietWatchIsNotAnEmptyTrain() = runTest {
        coEvery { http.request(any(), any(), any(), any(), any(), any()) } returns BackendHttpClient.HttpResponse(204, "")
        assertEquals(PresenceApiResult.Unchanged, api.sync("token", request))
    }
}
