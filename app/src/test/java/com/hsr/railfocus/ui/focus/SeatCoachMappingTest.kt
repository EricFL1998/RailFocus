package com.hsr.railfocus.ui.focus

import com.hsr.railfocus.domain.model.MembershipTier
import org.junit.Assert.assertEquals
import org.junit.Test

class SeatCoachMappingTest {

    @Test
    fun membershipTier_autoUpgradesCoachClass() {
        assertEquals(HsrCoachClass.SECOND, coachClassForTier(MembershipTier.CLASSIC))
        assertEquals(HsrCoachClass.SECOND, coachClassForTier(MembershipTier.SILVER))
        assertEquals(HsrCoachClass.FIRST, coachClassForTier(MembershipTier.GOLD))
        assertEquals(HsrCoachClass.BUSINESS, coachClassForTier(MembershipTier.PLATINUM))
        assertEquals(HsrCoachClass.BUSINESS, coachClassForTier(MembershipTier.DIAMOND))
    }

    @Test
    fun coachClasses_matchChinaHsrSeatLayouts() {
        assertEquals(listOf("A", "B", "C") to listOf("D", "F"), HsrCoachClass.SECOND.leftColumns to HsrCoachClass.SECOND.rightColumns)
        assertEquals(listOf("A", "C") to listOf("D", "F"), HsrCoachClass.FIRST.leftColumns to HsrCoachClass.FIRST.rightColumns)
        assertEquals(listOf("A") to listOf("C", "F"), HsrCoachClass.BUSINESS.leftColumns to HsrCoachClass.BUSINESS.rightColumns)
    }

    @Test
    fun randomCarriageForCoach_staysWithinCoachPool() {
        val rng = kotlin.random.Random(42)
        HsrCoachClass.entries.forEach { coach ->
            repeat(30) {
                val carriage = randomCarriageForCoach(coach, rng)
                assert(carriage in coach.carriagePool) {
                    "Expected $carriage in ${coach.carriagePool} for $coach"
                }
            }
        }
    }
}
