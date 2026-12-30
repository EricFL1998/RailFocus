package com.hsr.railfocus.data.remote.nearby

import com.hsr.railfocus.util.appJson
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class NearbyRoomModelsTest {

    @Test
    fun roomDecodesActualStationIdsAndLongUidsWithoutPrivateFields() {
        val source = """
            {
              "journeyCode":"7K3M9Q2W4X6Z","state":"ready","isHost":true,
              "memberCount":2,"revision":10,"serverTimeMs":1700000000000,"expiresAtMs":1700000120000,
              "route":{"path":[{"id":"南京南","name":"南京南"},{"id":"镇江南","name":"镇江南"}],
                "totalDurationMin":20,"totalDistanceKm":65,
                "edges":[{"from":{"id":"南京南"},"to":{"id":"镇江南"},"durationMin":20,"lineName":"京沪高铁",
                "distanceKm":65,"maxSpeedKmh":300}]},
              "position":{"carriageNumber":"5","seatNumber":"02A"},
              "members":[
                {"uid":2147483650,"nickname":"旅客甲","avatarSeed":42,"isHost":true,"ready":true,"carriageNumber":"5","seatNumber":"02A"},
                {"uid":2147483651,"nickname":"旅客乙","avatarSeed":43,"isHost":false,"ready":false}
              ]
            }
        """.trimIndent()
        val room = appJson.decodeFromString<NearbyRoomSnapshot>(source)
        val route = requireNotNull(room.route)
        assertEquals(listOf("南京南", "镇江南"), route.path.map { it.id })
        assertEquals("南京南", route.edges.single().from.id)
        assertEquals("镇江南", route.edges.single().to.id)
        assertEquals("京沪高铁", route.edges.single().lineName)
        assertEquals(2147483650L, room.members.first().uid)
        assertTrue(room.hasSelectedRoute)
        assertFalse(room.canStartGroup)
        assertFalse(room.members.last().hasSeat)
        assertNull(room.startAtMs)
        assertEquals("02A", room.position?.seatNumber)
        val fields = appJson.parseToJsonElement(appJson.encodeToString(room)).jsonObject
        assertFalse(fields.containsKey("focusType"))
        assertFalse(fields.containsKey("journal"))
        assertFalse(fields.containsKey("accountId"))
        val authorized = room.copy(members = room.members.mapIndexed { index, item ->
            item.copy(ready = true, carriageNumber = "5", seatNumber = if (index == 0) "02A" else "02B")
        })
        assertTrue(authorized.canStartGroup)
        assertTrue(authorized.allMembersReady)
        assertFalse(authorized.copy(isHost = false).canStartGroup)
        assertTrue(authorized.copy(memberCount = 1, members = emptyList()).canStartGroup)
        assertFalse(authorized.copy(state = "started", startAtMs = 1700000003000L).canStartGroup)
    }

    @Test
    fun oldSingleRoomAndLegacyFriendStayCompatible() {
        val single = appJson.decodeFromString<NearbyRoomSnapshot>(
            """{"journeyCode":"7K3M9Q2W4X6Z","state":"waiting_host","isHost":true,"memberCount":1,"revision":1,"serverTimeMs":1700000000000,"expiresAtMs":1700000120000}"""
        )
        assertFalse(single.isGroup)
        assertFalse(single.hasSelectedRoute)
        assertTrue(single.members.isEmpty())

        val legacy = appJson.decodeFromString<NearbyFriend>(
            """{"uid":10002,"nickname":"旅客","avatarSeed":1,"status":"friend"}"""
        )
        assertFalse(legacy.canInvite)
        assertTrue(legacy.copy(nearbyVerified = true).canInvite)
        assertFalse(legacy.copy(status = "incoming", nearbyVerified = true).canInvite)
    }

    @Test
    fun pendingAndMatchedResponsesAndTokenRedaction() {
        val pending = appJson.decodeFromString<NearbyConfirmation>("""{"status":"pending"}""")
        assertTrue(pending.isPending)
        assertFalse(pending.isMatched)
        val matched = appJson.decodeFromString<NearbyConfirmation>(
            """{"status":"matched","room":{"journeyCode":"7K3M9Q2W4X6Z","state":"waiting_host","isHost":false,"memberCount":2,"revision":2,"serverTimeMs":1700000000000,"expiresAtMs":1700000120000}}"""
        )
        assertTrue(matched.isMatched)
        val token = "ab".repeat(32)
        val challenge = appJson.decodeFromString<NearbyChallenge>(
            """{"token":"$token","expiresAtMs":1700000120000,"uid":10001,"nickname":"旅客","avatarSeed":1}"""
        )
        assertEquals(token, challenge.token)
        assertFalse(challenge.toString().contains(token))
        assertTrue(challenge.toString().contains("<redacted>"))
    }
}
