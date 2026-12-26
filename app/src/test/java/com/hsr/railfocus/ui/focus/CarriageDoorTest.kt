package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.ui.components.SpiritPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class CarriageDoorTest {
    private val peer = PassengerPeer("traveller", PassengerActivity.READ, 1, "南京南", "上海虹桥", false)
    private val cabins = HsrCoachClass.entries.flatMap { coach ->
        listOf(
            CarriageLayout(coach.rows, coach),
            CarriageLayout(coach.rows, coach, minWidth = 1_200f),
            CarriageLayout(coach.rows + 3, coach),
        )
    }

    @Test
    fun windowsAndSuitcasesLeaveBothDoorwaysClear() {
        for (cabin in cabins) {
            val halfDoor = 38f
            val rear = cabin.rearDoorX
            val front = cabin.frontDoorX
            assertTrue(rear >= halfDoor && front + halfDoor <= cabin.width)
            assertTrue(rear + halfDoor < front - halfDoor)
            for (x in cabin.windowStarts) {
                val width = cabin.windowWidth(x)
                assertTrue(width > 0f)
                assertTrue(x >= rear + halfDoor && x + width <= front - halfDoor)
            }
            for (slot in cabin.suitcases) {
                // 斜放后的箱壳和正面压纹也要避开门洞。
                val halfBox = (16f * abs(cos(slot.yaw)) + 11f * abs(sin(slot.yaw))) * slot.scale
                assertTrue(abs(slot.x - front) >= halfDoor + halfBox)
                assertTrue(abs(slot.x - rear) >= halfDoor + halfBox)
            }
        }
    }

    @Test
    fun passengersEnterAtTheFrontAndLeaveAtTheRearWalkingLeftAlongTheAisle() {
        for (cabin in cabins) for (index in 0 until cabin.seatCount) {
            val seat = CarriageSeatSlot(index, cabin.lanes)
            val boarding = DoorTransitAnimation(peer, seat, isBoarding = true, startMs = 120L, durationMs = 1_800L)
            val leaving = boarding.copy(isBoarding = false)
            val start = boarding.startMs
            val end = start + boarding.durationMs
            assertNull(boarding.position(start - 1, cabin))
            val entry = requireNotNull(boarding.position(start, cabin))
            assertEquals(cabin.frontDoorX, entry.x, 0.01f)
            assertEquals(cabin.wallZ, entry.z, 0.01f)
            assertSeated(cabin, seat, boarding.position(end, cabin))
            assertSeated(cabin, seat, leaving.position(start, cabin))
            val exit = requireNotNull(leaving.position(end - 1, cabin))
            assertEquals(cabin.rearDoorX, exit.x, 1f)
            assertEquals(cabin.wallZ, exit.z, 1f)
            assertNull(leaving.position(end, cabin))

            for (animation in listOf(boarding, leaving)) {
                val steps = animation.frames(cabin).zipWithNext()
                val label = "${cabin.coach}, width=${cabin.width}, seat=$index, boarding=${animation.isBoarding}"
                assertTrue(label, steps.all { (a, b) -> b.x <= a.x + 0.01f })
                // 在两步之间取样，排除刚好转向座位或离座的边界帧。
                val aisle = steps.filter { (a, b) ->
                    a.z == AISLE_Z && b.z == AISLE_Z && b.x < a.x && abs(a.x - cabin.sceneX(seat.x)) > 0.01f
                }
                assertTrue(label, aisle.isNotEmpty())
                assertTrue(label, aisle.all { (a, _) -> a.pose == SpiritPose.WALKING && a.leftward })
            }
        }
    }

    @Test
    fun transfersGoDirectlyBetweenSeatsWithoutRevisitingEitherDoor() {
        for (cabin in cabins) {
            val first = CarriageSeatSlot(0, cabin.lanes)
            val last = CarriageSeatSlot(cabin.seatCount - 1, cabin.lanes)
            val left = cabin.sceneX(first.x)
            val right = cabin.sceneX(last.x)
            assertTrue(left > cabin.rearDoorX + 38f && right < cabin.frontDoorX - 38f)
            for ((from, to) in listOf(first to last, last to first)) {
                val transfer = DoorTransitAnimation(
                    peer, to, isBoarding = false, startMs = 120L, durationMs = 1_300L, fromSeat = from,
                )
                assertSeated(cabin, from, transfer.position(transfer.startMs, cabin))
                assertSeated(cabin, to, transfer.position(transfer.startMs + transfer.durationMs, cabin))
                val path = transfer.frames(cabin)
                assertTrue(path.all { it.x >= left - 0.01f && it.x <= right + 0.01f })
                assertTrue(path.any { it.z == AISLE_Z && it.x > left && it.x < right })
            }
        }
    }

    private fun DoorTransitAnimation.frames(cabin: CarriageLayout) =
        (startMs until startMs + durationMs step 20L).map { requireNotNull(position(it, cabin)) }

    private fun assertSeated(cabin: CarriageLayout, seat: CarriageSeatSlot, position: CarriagePosition?) {
        requireNotNull(position)
        assertEquals(SpiritPose.SEATED, position.pose)
        assertEquals(cabin.sceneX(seat.x), position.x, 0.01f)
        assertEquals(seat.row.z, position.z, 0.01f)
    }
}
