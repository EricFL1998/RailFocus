package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.PassengerActivity
import com.hsr.railfocus.domain.model.PassengerPeer
import com.hsr.railfocus.ui.components.SpiritPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SeatDepartureTest {
    private val start = 12_345L

    @Test
    fun seatBackTrayStaysAnchoredAndReachesTheSameWorkSurfaceAtEveryPitch() {
        for (coach in listOf(HsrCoachClass.SECOND, HsrCoachClass.FIRST)) {
            val first = coach == HsrCoachClass.FIRST
            for (pitch in listOf(coach.landscapePitch.start, coach.landscapePitch.endInclusive)) {
                for (scale in listOf(1f, 0.91f, 0.855f, 0.91f * 0.855f)) {
                    val frames = (0..100).map { SeatBackTray(pitch / scale, first, it / 100f) }
                    val folded = frames.first()
                    assertEquals(pitch, (folded.pin + 27.5f) * scale, 0.001f)
                    assertTrue(folded.edgeY < -55f)
                    assertEquals(0f, folded.lean)
                    assertTrue(frames[26].lean > 0f)
                    assertEquals(folded.edgeX, frames[28].edgeX)
                    assertEquals(folded.edgeY, frames[28].edgeY)
                    for ((step, frame) in frames.withIndex()) {
                        assertEquals(folded.pin, frame.pin)
                        assertTrue(frame.edgeX >= 8.99f && frame.edgeY <= TraySlot.PIN_Y)
                        if (!first || step <= 54) assertEquals(0f, frame.extension)
                        if (frame.extension > 0f) assertEquals(TraySlot.PIN_Y, frame.edgeY, 0.001f)
                        val radius = kotlin.math.hypot(
                            frame.edgeX + frame.extension - frame.pin, frame.edgeY - TraySlot.PIN_Y,
                        )
                        assertEquals(folded.pin - (if (first) 15f else 9f), radius, 0.001f)
                        if (step in 26..69) {
                            assertEquals(frame.gripX, frame.handX, 0.001f)
                            assertEquals(frame.gripY, frame.handY, 0.001f)
                        }
                    }
                    for (flat in frames.drop(82)) {
                        assertEquals(0f, flat.lean)
                        assertEquals(9f, flat.edgeX, 0.001f)
                        assertEquals(TraySlot.PIN_Y, flat.edgeY, 0.001f)
                        assertEquals(if (first) 6f else 0f, flat.extension, 0.001f)
                        assertTrue(flat.pin - flat.extension >= 33.5f)
                    }
                }
            }
        }
    }

    @Test
    fun firstClassPullsTheSameSizePanelCloserOnlyAfterLoweringIt() {
        val second = CarriageLayout(5, HsrCoachClass.SECOND)
        val first = CarriageLayout(5, HsrCoachClass.FIRST)
        val gap = first.pitch - second.pitch
        for (step in 0..100) {
            val progress = step / 100f
            val fixed = SeatBackTray(second.pitch, false, progress)
            val sliding = SeatBackTray(first.pitch, true, progress)
            assertEquals(0f, fixed.extension)
            assertTrue(sliding.extension in 0f..gap)
            if (step <= 28) assertEquals(fixed.edgeX + gap, sliding.edgeX, 0.001f)
            if (step >= 69) assertEquals(fixed.edgeX, sliding.edgeX, 0.001f)
        }
        val beforePull = SeatBackTray(first.pitch, true, 0.54f)
        val afterPull = SeatBackTray(first.pitch, true, 0.69f)
        assertEquals(TraySlot.PIN_Y, beforePull.edgeY)
        assertEquals(gap, beforePull.handX - afterPull.handX, 0.001f)
    }

    @Test
    fun incomingPassengersCarryTheirDeskItemFromTheDoorToTheSeatInEveryClass() {
        for (coach in HsrCoachClass.entries) {
            val cabin = CarriageLayout(coach.rows, coach)
            for (activity in PassengerActivity.entries) {
                val peer = PassengerPeer("a", activity, 3, "南京南", "上海虹桥", false, seatClass = coach.seatClass)
                val transit = DoorTransitAnimation(peer, 1, true, start, 1_800L)
                val carried = activity.takeIf { it.item.onTable }
                assertEquals(carried, transit.carriedActivity)
                assertEquals(SpiritPose.WALKING, transit.position(start, cabin)?.pose)
                assertEquals(SpiritPose.SEATED, transit.position(start + transit.durationMs, cabin)?.pose)
                assertNull(transit.copy(isBoarding = false).carriedActivity)
            }
        }
    }

    @Test
    fun leavingBeforePlacementKeepsTheItemAndRetractsTheTrayFromItsCurrentAngle() {
        for (activity in PassengerActivity.entries.filter { it.requiresUprightSeat }) {
            for (progress in listOf(0f, 0.2f, 0.5f, 0.8f, TRAY_UNFOLDED)) {
                val departure = SeatDeparture(start, activity, 0f, progress, initialPacked = 1f)
                assertEquals(activity, departure.carriedActivity)
                assertEquals(progress, departure.trayAt(start))
                if (progress > 0f) assertTrue(departure.trayAt(start + 80) < progress)
                assertEquals(1f, departure.packedAt(start))
                assertEquals(0f, departure.trayAt(departure.readyAtMs))
                val transfer = DoorTransitAnimation(
                    PassengerPeer("a", activity, 3, "南京南", "上海虹桥", false, seatClass = HsrCoachClass.BUSINESS.seatClass),
                    1, false, departure.readyAtMs, 1_300L, fromSeatIndex = 2, departure = departure,
                )
                assertEquals(activity, transfer.carriedActivity)
            }
        }
    }

    @Test
    fun laptopClosesBeforeBeingPickedUpAndTableFoldsOnlyOnceClear() {
        for (activity in listOf(PassengerActivity.CODE, PassengerActivity.WORK)) {
            val departure = SeatDeparture(start, activity, 0f, 1f)
            with(departure) {
                assertEquals(activity, carriedActivity)
                assertTrue(trayAt(start + 160) in TRAY_UNFOLDED..0.99f)
                assertEquals(0f, packedAt(start + 160))
                assertEquals(TRAY_UNFOLDED, trayAt(start + 530), 0.0001f)
                assertTrue(packedAt(start + 530) in 0.1f..0.9f)
                assertEquals(1f, packedAt(start + 1_000))
                assertTrue(trayAt(start + 1_000) in 0.1f..0.8f)
            }
        }
    }

    @Test
    fun everyActivityPutsAwayPropsAndResetsTheSeatBeforeSteppingIntoTheAisle() {
        val coach = HsrCoachClass.BUSINESS
        val cabin = CarriageLayout(coach.rows, coach, leftward = true)
        for (activity in PassengerActivity.entries) {
            val peer = PassengerPeer("a", activity, 3, "南京南", "上海虹桥", false, seatClass = coach.seatClass)
            val desk = activity.requiresUprightSeat
            val departure = SeatDeparture(start, activity, if (desk) 0f else 1f, if (desk) 1f else 0f)
            assertEquals(activity, departure.carriedActivity)
            val ready = departure.readyAtMs
            for (from in listOf(null, 5)) {
                val transit = DoorTransitAnimation(peer, 1, false, ready, 1_300L, from, departure)
                for (now in start until ready step 17L) {
                    assertNull(transit.position(now, cabin))
                    if (departure.packedAt(now) < 1f) {
                        if (desk) assertTrue(departure.trayAt(now) >= TRAY_UNFOLDED)
                        else assertEquals(1f, departure.reclineAt(now))
                    }
                }
                assertEquals(1f, departure.packedAt(ready - 1L))
                assertEquals(0f, departure.trayAt(ready - 1L))
                assertEquals(0f, departure.reclineAt(ready - 1L))
                assertEquals(SpiritPose.SEATED, transit.position(ready, cabin)?.pose)
                assertEquals(SpiritPose.WALKING, transit.position(ready + 200, cabin)?.pose)
            }
        }
    }

    @Test
    fun interruptingAnAdjustmentPreservesTheCurrentAngleAndDoesNotCreateProps() {
        val seat = SeatDeparture(start, PassengerActivity.READ, 0.6f, 0f)
        assertEquals(0.6f, seat.reclineAt(start))
        val bookClosed = start + PassengerItem.BOOK.packMs
        assertEquals(0.6f, seat.reclineAt(bookClosed))
        assertEquals(0.3f, seat.reclineAt(bookClosed + 360), 0.001f)
        for (progress in listOf(0f, 0.15f, 0.31f, 0.63f, 0.79f, 0.9f)) {
            val tray = SeatDeparture(start, PassengerActivity.WORK, 0f, progress)
            assertEquals(progress >= TRAY_UNFOLDED, tray.carriedActivity != null)
            assertEquals(progress, tray.trayAt(start))
            val samples = (start..tray.readyAtMs step 16L).map { tray.trayAt(it) }
            assertTrue(samples.zipWithNext().all { (a, b) -> a >= b })
            assertEquals(0f, samples.last())
            if (progress < TRAY_UNFOLDED) assertEquals(1f, tray.packedAt(start))
        }
    }

    @Test
    fun onlyVisibleItemsAreCarriedAndInterruptedPickupContinuesFromTheCurrentPose() {
        for (activity in PassengerActivity.entries) {
            val waiting = if (activity.requiresUprightSeat) 0f else 0.28f
            assertNull(SeatDeparture(start, activity, 0f, waiting).carriedActivity)
            val tray = if (activity.requiresUprightSeat) TRAY_UNFOLDED else 0f
            val pickup = SeatDeparture(start, activity, 0f, tray, initialPacked = 0.42f)
            assertEquals(activity, pickup.carriedActivity)
            assertEquals(0.42f, pickup.packedAt(start))
            assertEquals(1f, pickup.packedAt(pickup.readyAtMs))
            val lowered = SeatDeparture(start, activity, 0f, tray, initialPacked = 1f, initialLower = 0.6f)
            assertEquals(0.6f, lowered.lowerAt(start))
            assertEquals(0f, lowered.lowerAt(lowered.readyAtMs))
        }
    }

    @Test
    fun rightHandChangesTasksOnlyWhenThePenOrLidHasBeenPutAway() {
        assertEquals(TrayHand.ACTIVITY, trayHand(1f, 0f, laptop = true))
        assertEquals(TrayHand.LAPTOP_LID, trayHand(0.98f, 0f, laptop = true))
        assertEquals(TrayHand.LAPTOP_LID, trayHand(TRAY_UNFOLDED, 0f, laptop = true))
        assertEquals(TrayHand.TRAY, trayHand(TRAY_UNFOLDED, 0.01f, laptop = true))
        for (progress in listOf(1f, TRAY_UNFOLDED)) {
            assertEquals(TrayHand.ACTIVITY, trayHand(progress, 0f, laptop = false))
            assertEquals(TrayHand.ACTIVITY, trayHand(progress, TOOLS_STOWED - 0.01f, laptop = false))
            assertEquals(TrayHand.TRAY, trayHand(progress, TOOLS_STOWED, laptop = false))
        }
        for (laptop in listOf(false, true)) {
            assertEquals(TrayHand.TRAY, trayHand(0.4f, 0f, laptop))
            assertEquals(TrayHand.TRAY, trayHand(0.4f, 1f, laptop))
        }
    }

    @Test
    fun leftForearmPointsForwardThroughoutPickupAndOnBothSidesOfTheTrain() {
        for (item in PassengerItem.entries.filter { it.onTable }) {
            for (leftNear in listOf(false, true)) {
                val tucked = item.pickupPose(1f, 0f, leftNear)
                assertTrue("$item held behind the chest", tucked.palmX > 13f)
                for (i in 0..100) {
                    val pose = item.pickupPose(i / 100f, 0f, leftNear)
                    assertTrue("$item at step $i", pose.palmX > pose.elbowX)
                    assertTrue(pose.palmX in pose.x..(pose.x + pose.halfWidth))
                    assertEquals("$item slipped at step $i", tucked.palmX - tucked.x, pose.palmX - pose.x, 0.001f)
                    assertTrue(if (leftNear) pose.palmZ > pose.z else pose.palmZ < pose.z)
                }
            }
        }
    }

    @Test
    fun leftPalmStaysOnTheOuterCoverAsItTurnsUpright() {
        for (item in PassengerItem.entries.filter { it.onTable }) {
            if (item == PassengerItem.CUP || item == PassengerItem.BENTO) continue
            for (leftNear in listOf(false, true)) {
                for (i in 0..100) {
                    val pose = item.pickupPose(i / 100f, 0f, leftNear)
                    val angle = pose.turn * PI / 2
                    // 沿封面法线量掌心高度，手不能陷进封面或离开表面。
                    val outward = if (leftNear) pose.palmZ - pose.z else pose.z - pose.palmZ
                    val height = outward * sin(angle) + (pose.y - pose.palmY) * cos(angle)
                    assertTrue("$item at step $i, palm height $height", height in 1.2..1.95)
                }
            }
        }
    }

    @Test
    fun theLeftHandKeepsTheItemBehindTheTrayEdgeWhileTheRightArmFoldsIt() {
        for (item in PassengerItem.entries.filter { it.onTable }) {
            val held = item.pickupPose(1f, 0f, leftNear = false)
            assertTrue(held.z < -5.3f)
            assertEquals(1f, held.grip)
            val opposite = item.pickupPose(1f, 0f, leftNear = true)
            assertEquals(-held.z, opposite.z)
            assertEquals(-held.palmZ, opposite.palmZ)
            assertEquals(held.palmX, opposite.palmX)
            assertTrue((held.x + held.halfWidth - 13f) * PASSENGER_UNIT - 2f < TraySlot.PIN_X)
            if (item == PassengerItem.CUP || item == PassengerItem.BENTO) assertEquals(0f, held.turn)
            else assertEquals(1f, held.turn)
        }
    }

    @Test
    fun aFullCoachCanPackInParallelWithinTheStopWindow() {
        val wait = SeatDeparture(start, PassengerActivity.CODE, 0f, 1f).readyAtMs - start
        for (count in listOf(1, 2, 4, 12, 30)) {
            val plan = CarriageBoardingScheduler.computePlan(count, wait)
            assertTrue(wait + plan.totalWindowMs <= CarriageBoardingScheduler.MAX_TOTAL_BOARDING_MS)
        }
    }
}
