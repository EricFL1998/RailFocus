package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerPeer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class CarriageSeatingTest {
    private val deskActivities = listOf(
        PassengerActivity.CODE, PassengerActivity.WORK, PassengerActivity.LEARN,
        PassengerActivity.WRITE, PassengerActivity.RESEARCH, PassengerActivity.OTHER,
        PassengerActivity.DRAW, PassengerActivity.DRINK, PassengerActivity.EAT,
    )

    private fun passenger(id: Int) = PassengerPeer(
        "passenger-$id", PassengerActivity.READ, id, "南京南", "上海虹桥", id == 0,
    )

    @Test
    fun recliningIsLimitedToBusinessAndFollowsPassengersAcrossRosterRefreshes() {
        val peers = listOf(
            passenger(0), passenger(1).copy(activity = PassengerActivity.CODE),
            passenger(2).copy(activity = PassengerActivity.MUSIC), passenger(3).copy(activity = PassengerActivity.WORK),
        )
        val business = HsrCoachClass.BUSINESS
        assertTrue(HsrCoachClass.SECOND.recliningPassengers(peers).isEmpty())
        assertTrue(HsrCoachClass.FIRST.recliningPassengers(peers).isEmpty())
        assertTrue(business.recliningPassengers(emptyList()).isEmpty())
        val reclining = business.recliningPassengers(peers)
        assertEquals(setOf("passenger-0", "passenger-2"), reclining)
        assertEquals(reclining, business.recliningPassengers(peers.reversed()))
    }

    @Test
    fun deskActivitiesStayUprightEvenWhenTheEntireCoachIsDoingTheSameThing() {
        for (activity in deskActivities) {
            val peers = List(4) { passenger(it).copy(activity = activity) }
            assertTrue(activity.name, HsrCoachClass.BUSINESS.recliningPassengers(peers).isEmpty())
            val motion = BusinessSeatMotion(Random(42))
            motion.sync(peers)
            repeat(30) {
                motion.advance(120_000L)
                assertTrue(activity.name, motion.reclining.isEmpty())
            }
        }
    }

    @Test
    fun switchingToDeskWorkCancelsRecliningWithoutStoppingOtherPassengers() {
        val motion = BusinessSeatMotion(Random(42))
        val reader = passenger(0)
        val worker = passenger(1).copy(activity = PassengerActivity.WORK)
        motion.sync(listOf(reader, worker))
        assertEquals(setOf(reader.sessionId), motion.reclining)
        motion.advance(19_000L)
        val coder = reader.copy(activity = PassengerActivity.CODE)
        val listener = worker.copy(activity = PassengerActivity.MUSIC)
        motion.sync(listOf(coder, listener))
        assertEquals(setOf(listener.sessionId), motion.reclining)
        motion.advance(19_999L)
        assertEquals(setOf(listener.sessionId), motion.reclining)
        motion.advance(25_001L)
        assertTrue(motion.reclining.isEmpty())
        repeat(8) {
            motion.advance(120_000L)
            assertTrue(coder.sessionId !in motion.reclining)
        }
    }

    @Test
    fun businessMixesPosturesForActivitiesThatAllowReclining() {
        for (activity in PassengerActivity.entries - deskActivities) {
            val peers = List(4) { passenger(it).copy(activity = activity) }
            val coach = HsrCoachClass.BUSINESS
            val reclining = coach.recliningPassengers(peers)
            assertTrue(reclining.size in 1 until peers.size)
            assertEquals(reclining, coach.recliningPassengers(peers.reversed()))
            assertEquals(coach.recliningPassengers(peers.take(1)), reclining.intersect(setOf("passenger-0")))
            val motion = BusinessSeatMotion(Random(42))
            motion.sync(peers)
            motion.advance(45_000L)
            assertTrue(activity.name, motion.reclining != reclining)
        }
    }

    @Test
    fun soloPassengerAlternatesAfterAnInitialWaitAndLongerRestPeriods() {
        val motion = BusinessSeatMotion(Random(42))
        val peer = passenger(0)
        motion.sync(listOf(peer))
        motion.advance(19_999L)
        assertEquals(setOf(peer.sessionId), motion.reclining)
        motion.advance(25_001L)
        assertTrue(motion.reclining.isEmpty())
        repeat(4) {
            val before = motion.reclining
            motion.advance(59_999L)
            assertEquals(before, motion.reclining)
            motion.advance(60_001L)
            assertEquals(before.isEmpty(), peer.sessionId in motion.reclining)
        }
    }

    @Test
    fun fullCoachStaggersEachChangeAndKeepsTheScheduleAcrossRefreshes() {
        val motion = BusinessSeatMotion(Random(12))
        val peers = List(12, ::passenger)
        motion.sync(peers)
        val initial = motion.reclining
        val changed = mutableSetOf<String>()
        for (index in peers.indices) {
            val before = motion.reclining
            if (index == 0) {
                motion.advance(45_000L)
            } else {
                motion.sync(peers.reversed())
                motion.advance(4_999L)
                assertEquals(before, motion.reclining)
                motion.advance(1L)
            }
            val after = motion.reclining
            val id = ((before - after) + (after - before)).single()
            assertTrue(changed.add(id))
        }
        assertEquals(peers.map { it.sessionId }.toSet() - initial, motion.reclining)
    }

    @Test
    fun replacementPassengersDoNotInheritTheOldPostureOrTimer() {
        val seat = CarriageSeating(HsrCoachClass.BUSINESS, "01F")
        val motion = requireNotNull(seat.businessMotion)
        val reader = passenger(0)
        seat.assign(listOf(reader))
        motion.advance(45_000L)
        assertTrue(motion.reclining.isEmpty())
        seat.assign(listOf(reader.copy(avatarSeed = 5)))
        assertTrue(motion.reclining.isEmpty())
        val newcomer = reader.copy(sessionId = "new")
        seat.assign(listOf(newcomer))
        motion.advance(19_999L)
        assertEquals(setOf("new"), motion.reclining)
        seat.assign(emptyList())
        motion.advance(300_000L)
        assertTrue(motion.reclining.isEmpty())
        assertEquals(null, CarriageSeating(HsrCoachClass.FIRST, null).businessMotion)
        assertEquals(null, CarriageSeating(HsrCoachClass.SECOND, null).businessMotion)
    }

    @Test
    fun luggageTracksOccupancyAsTheCoachFillsAndEmpties() {
        for (coach in HsrCoachClass.entries) {
            val width = coach.seatLanes().size
            fun bags(passengers: Int): Int {
                val rows = maxOf(coach.rows, (passengers + width - 1) / width)
                val count = CarriageLayout(rows, coach).rackBagCount(passengers)
                assertTrue(count in 0..rows * 2)
                return count
            }

            assertEquals(0, bags(0))
            assertEquals(0, bags(1))
            assertEquals(1, bags(2))
            assertTrue(bags(8) > bags(2))
            assertTrue(bags(30) > bags(8))
            for (passengers in 60 downTo 2) {
                assertTrue(bags(passengers - 1) <= bags(passengers))
            }
        }
    }

    @Test
    fun floorSuitcasesFollowBoardingAndStayOutOfTheAisle() {
        for (coach in HsrCoachClass.entries) {
            val cabin = CarriageLayout(coach.rows, coach)
            val capacity = if (coach == HsrCoachClass.BUSINESS) 3 else 4
            assertEquals(
                listOf(1, 2, 3, capacity, 2, 1),
                listOf(1, 8, 12, 30, 8, 1).map(cabin::suitcaseCount),
            )
            for (slot in cabin.suitcases) {
                // 箱壳宽 32、深 20，正面压纹额外凸出 1。
                val halfDepth = (16f * abs(sin(slot.yaw)) + 11f * cos(slot.yaw)) * slot.scale
                val halfWidth = (16f * cos(slot.yaw) + 11f * abs(sin(slot.yaw))) * slot.scale
                assertTrue(slot.z - halfDepth >= cabin.wallZ)
                assertTrue(slot.z + halfDepth <= -AISLE_HALF)
                assertTrue(slot.x + halfWidth <= cabin.width)
                val reach = if (coach == HsrCoachClass.BUSINESS) 42f else 34f
                assertTrue(slot.x - halfWidth > cabin.rowXFromHead(0) + reach)
            }
        }
    }

    @Test
    fun seatsTouchAcrossEachBankWithOnlyOneOpenAisle() {
        for (coach in HsrCoachClass.entries) {
            val lanes = coach.seatLanes()
            var aisles = 0
            for ((a, b) in lanes.zipWithNext()) {
                val clearance = b.z - a.z - (a.width + b.width) / 2f
                if (a.rear != b.rear) {
                    assertEquals(AISLE_HALF * 2f, clearance, 0.01f)
                    aisles++
                } else {
                    assertEquals(0f, clearance, 0.01f)
                }
            }
            assertEquals(1, aisles)
        }
    }

    @Test
    fun ticketDeterminesCoachAndSeat() {
        val coachCodes = listOf("second", "first", "special")
        val columns = listOf("ABC|DF", "AC|DF", "A|CF")
        for ((i, coach) in HsrCoachClass.entries.withIndex()) {
            assertEquals(coachCodes[i], coach.seatClass.code)
            for (number in coach.carriagePool) {
                assertEquals(coach, FocusSessionUiState(carriageNumber = number.toString()).coach)
            }
            val lanes = coach.seatLanes()
            val letters = lanes.partition { it.rear }.toList().joinToString("|") { group ->
                group.joinToString("") { it.letter }
            }
            assertEquals(columns[i], letters)
            for (row in 1..coach.rows) for ((j, lane) in lanes.withIndex()) {
                val layout = CarriageSeating(coach, "0$row${lane.letter}")
                val seats = layout.assign(List(45, ::passenger).reversed())
                assertEquals((row - 1) * lanes.size + j, seats.getValue("passenger-0"))
                assertEquals(45, seats.values.toSet().size)
                assertTrue(seats.values.all { it in 0 until 45 + lanes.lastIndex })
            }
        }
    }

    @Test
    fun ticketRowsStartAtTheFrontAndWindowSeatsStayOnTheCorrectSide() {
        for (coach in HsrCoachClass.entries) for (leftward in listOf(false, true)) {
            val base = CarriageLayout(coach.rows, coach, leftward = leftward)
            val crowded = CarriageLayout(coach.rows + 3, coach, leftward = leftward)
            val letters = coach.leftColumns + coach.rightColumns
            for (scene in listOf(base, base.forLandscape(790f), crowded)) {
                val slots = (0 until scene.seatCount).map { scene.seatForTicket(it) }
                assertEquals(scene.seatCount, slots.map { it.index }.toSet().size)
                assertEquals(scene.slots.last().x, slots.first().x, 0.001f)
                assertEquals(scene.slots.first().x, slots.last().x, 0.001f)
                for (row in 1..coach.rows) {
                    val ordered = letters.map { letter ->
                        val seat = CarriageSeating(coach, "0$row$letter")
                        val slot = scene.seatForTicket(seat.ownSeat)
                        assertEquals(letter, slot.row.letter)
                        assertEquals(scene.rowXFromHead(row - 1), slot.x, 0.001f)
                        assertEquals((row - 1) * scene.pitch, slots.first().x - slot.x, 0.001f)
                        slot.row.z
                    }
                    assertTrue(ordered.zipWithNext().all { (a, b) -> if (leftward) a > b else a < b })
                }
            }
            // 车尾扩编时，首排和末排相对前门的距离都不能发生变化。
            for (row in 0 until coach.rows) {
                assertEquals(base.frontDoorX - base.rowXFromHead(row), crowded.frontDoorX - crowded.rowXFromHead(row), 0.001f)
            }
        }
    }

    @Test
    fun authenticatedGroupUsesServerSeatsAndNotAnonymousAllocation() {
        val seating = CarriageSeating(HsrCoachClass.SECOND, "02A")
        val members = listOf(
            passenger(0).copy(assignedSeat = "02A", groupNickname = "Host"),
            passenger(1).copy(assignedSeat = "02B", groupNickname = "Guest"),
            passenger(2).copy(assignedSeat = "05F", groupNickname = "Guest2"),
        )
        val result = seating.assign(members)
        assertEquals(5, result["passenger-0"])
        assertEquals(6, result["passenger-1"])
        assertEquals(24, result["passenger-2"])
        assertEquals(result, seating.assign(members.reversed()))
    }

    @Test
    fun onlyTheLastRowMovesUpToReplaceDepartures() {
        val layout = CarriageSeating(HsrCoachClass.SECOND, "05F")
        val crowd = List(45, ::passenger)
        val initial = layout.assign(crowd)
        assertEquals(initial, layout.assign(crowd.reversed()))
        val leaving = initial.entries.first { it.value == 2 }.key
        val remaining = crowd.filterNot { it.sessionId == leaving }
        val next = layout.assign(remaining.reversed())
        assertEquals(24, next.getValue("passenger-0"))
        assertEquals(next.size, next.values.toSet().size)
        val moved = next.filter { (id, seat) -> initial[id] != seat }
        assertEquals(1, moved.size)
        assertEquals(2, moved.values.single())
        assertTrue(initial.getValue(moved.keys.single()) >= 40)
        assertTrue((0 until 40).all { it in next.values })
        val exchange = layout.assign(remaining.filterNot { next[it.sessionId] == 8 } + passenger(56))
        assertEquals(8, exchange["passenger-56"])
        assertEquals(1, exchange.keys.count { it !in next })
        for ((id, seat) in next) if (id in exchange) assertEquals(seat, exchange[id])
    }

    @Test
    fun vacanciesAreLimitedToTheLastRowWhenThereAreMorePeopleThanTheBaseCoach() {
        for (coach in HsrCoachClass.entries) {
            val seating = CarriageSeating(coach, "01A")
            val width = seating.lanes.size
            var peers = List(59, ::passenger)
            while (peers.size >= coach.rows * width) {
                val assignments = seating.assign(peers)
                assertEquals(0, assignments["passenger-0"])
                val occupied = assignments.values.toSet()
                assertEquals(peers.size, occupied.size)
                val fullRows = peers.size / width
                assertTrue((0 until fullRows * width).all { it in occupied })
                assertTrue(occupied.max() < ((peers.size + width - 1) / width) * width)
                peers = peers.filterIndexed { i, _ -> i != 1 }
            }
        }
    }
}
