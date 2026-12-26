package com.hsr.railfocus.wearsync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class JourneyProtocolTest {
    private val trip = JourneySnapshot(
        atMillis = 100_000, phase = Phase.RUNNING, controlId = "abc", elapsedSec = 10, durationSec = 60,
        origin = "北京南", destination = "天津", nextStation = "武清",
    )

    @Test
    fun wireRoundTripIncludesStationsAndControlId() {
        assertEquals(trip, JourneyProtocol.snapshot(JourneyProtocol.encode(trip)))
        val request = JourneyRequest(Action.PAUSE, "abc")
        assertEquals(request, JourneyProtocol.request(JourneyProtocol.encode(request)))
    }

    @Test
    fun invalidPacketsCannotControlAnActiveTimer() {
        assertNull(JourneyProtocol.snapshot(null))
        assertNull(JourneyProtocol.snapshot("""{"phase":"RUNNING","atMillis":1}""".encodeToByteArray()))
        assertNull(JourneyProtocol.request("""{"action":"STOP"}""".encodeToByteArray()))
        assertNull(JourneyProtocol.request(ByteArray(10_000)))
        assertFalse(JourneyRequest(Action.RESUME, "abc").canControl(trip))
        assertFalse(JourneyRequest(Action.PAUSE, "old").canControl(trip))
    }

    @Test
    fun timeProjectionClampsAndNeverConfirmsAnArrival() {
        assertEquals(10, trip.elapsedAt(99_000))
        assertEquals(11, trip.elapsedAt(101_999))
        assertEquals(60, trip.elapsedAt(200_000))
        assertEquals(Phase.RUNNING, trip.phase)
        assertEquals(10, trip.copy(phase = Phase.PAUSED).elapsedAt(200_000))
        assertEquals(110, trip.copy(durationSec = 0).elapsedAt(200_000))
    }
}
