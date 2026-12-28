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

class BusinessDepartureTest {
    private val start = 12_345L

    @Test
    fun laptopClosesBeforeBeingPickedUpAndTableFoldsOnlyOnceClear() {
        for (activity in listOf(PassengerActivity.CODE, PassengerActivity.WORK)) {
            val departure = BusinessDeparture(start, activity, 0f, 1f)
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
            val departure = BusinessDeparture(start, activity, if (desk) 0f else 1f, if (desk) 1f else 0f)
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
        val seat = BusinessDeparture(start, PassengerActivity.READ, 0.6f, 0f)
        assertEquals(0.6f, seat.reclineAt(start))
        val bookClosed = start + PassengerItem.BOOK.packMs
        assertEquals(0.6f, seat.reclineAt(bookClosed))
        assertEquals(0.3f, seat.reclineAt(bookClosed + 360), 0.001f)
        for (progress in listOf(0f, 0.15f, 0.31f, 0.63f, 0.79f, 0.9f)) {
            val tray = BusinessDeparture(start, PassengerActivity.WORK, 0f, progress)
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
            assertNull(BusinessDeparture(start, activity, 0f, waiting).carriedActivity)
            val tray = if (activity.requiresUprightSeat) TRAY_UNFOLDED else 0f
            val pickup = BusinessDeparture(start, activity, 0f, tray, initialPacked = 0.42f)
            assertEquals(activity, pickup.carriedActivity)
            assertEquals(0.42f, pickup.packedAt(start))
            assertEquals(1f, pickup.packedAt(pickup.readyAtMs))
            val lowered = BusinessDeparture(start, activity, 0f, tray, initialPacked = 1f, initialLower = 0.6f)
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
        val wait = BusinessDeparture(start, PassengerActivity.CODE, 0f, 1f).readyAtMs - start
        for (count in listOf(1, 2, 4, 12, 30)) {
            val plan = CarriageBoardingScheduler.computePlan(count, wait)
            assertTrue(wait + plan.totalWindowMs <= CarriageBoardingScheduler.MAX_TOTAL_BOARDING_MS)
        }
    }
}
