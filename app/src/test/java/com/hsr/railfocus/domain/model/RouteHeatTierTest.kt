package com.hsr.railfocus.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteHeatTierTest {

    @Test
    fun `经过次数正确映射到7档热度色阶`() {
        assertEquals(RouteHeatTier.FIRST_TRACK, RouteHeatTier.fromCount(0))
        assertEquals(RouteHeatTier.FIRST_TRACK, RouteHeatTier.fromCount(1))
        assertEquals(RouteHeatTier.FIRST_TRACK, RouteHeatTier.fromCount(2))
        assertEquals(RouteHeatTier.FAMILIAR_JADE, RouteHeatTier.fromCount(3))
        assertEquals(RouteHeatTier.FAMILIAR_JADE, RouteHeatTier.fromCount(9))
        assertEquals(RouteHeatTier.SKYLINE_BLUE, RouteHeatTier.fromCount(10))
        assertEquals(RouteHeatTier.SKYLINE_BLUE, RouteHeatTier.fromCount(29))
        assertEquals(RouteHeatTier.AMETHYST_LINE, RouteHeatTier.fromCount(30))
        assertEquals(RouteHeatTier.AMETHYST_LINE, RouteHeatTier.fromCount(99))
        assertEquals(RouteHeatTier.GILDED_GOLD, RouteHeatTier.fromCount(100))
        assertEquals(RouteHeatTier.GILDED_GOLD, RouteHeatTier.fromCount(299))
        assertEquals(RouteHeatTier.CRIMSON_BLAZE, RouteHeatTier.fromCount(300))
        assertEquals(RouteHeatTier.CRIMSON_BLAZE, RouteHeatTier.fromCount(999))
        assertEquals(RouteHeatTier.COSMIC_AURORA, RouteHeatTier.fromCount(1000))
        assertEquals(RouteHeatTier.COSMIC_AURORA, RouteHeatTier.fromCount(2500))
    }

    @Test
    fun `越往高档线宽递增且100次以上解锁高光炽芯`() {
        val tiers = RouteHeatTier.entries
        for (i in 1 until tiers.size) {
            assertTrue(tiers[i].minCount > tiers[i - 1].minCount)
            assertTrue(tiers[i].lineWidth > tiers[i - 1].lineWidth)
            assertTrue(tiers[i].glowWidth > tiers[i - 1].glowWidth)
        }
        assertEquals(0f, RouteHeatTier.AMETHYST_LINE.coreOpacity, 1e-4f)
        assertTrue(RouteHeatTier.GILDED_GOLD.coreOpacity > 0f)
        assertTrue(RouteHeatTier.CRIMSON_BLAZE.coreOpacity > RouteHeatTier.GILDED_GOLD.coreOpacity)
        assertTrue(RouteHeatTier.COSMIC_AURORA.coreOpacity > RouteHeatTier.CRIMSON_BLAZE.coreOpacity)
    }
}
