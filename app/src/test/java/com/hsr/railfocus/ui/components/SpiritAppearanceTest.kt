package com.hsr.railfocus.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpiritAppearanceTest {

    @Test
    fun `legacy seeds 0 to 15 map to base body with default headwear`() {
        for (seed in 0..15) {
            val appearance = SpiritAppearance.fromSeed(seed)
            val expectedBody = SpiritBody.entries[seed % SpiritBody.entries.size]
            assertEquals(expectedBody, appearance.body)
            assertEquals(expectedBody.defaultHeadwear, appearance.headwear)
        }
    }

    @Test
    fun `packed body and headwear round-trip losslessly for every combination`() {
        for (body in SpiritBody.entries) {
            for (headwear in SpiritHeadwear.entries) {
                val original = SpiritAppearance(body = body, headwear = headwear)
                val encoded = original.encodeSeed()
                assertTrue("Encoded seed must fit server 0..65535 range: $encoded", encoded in 0..65535)
                assertEquals(original, SpiritAppearance.fromSeed(encoded))
            }
        }
    }

    @Test
    fun `unknown headwear id in packed seed falls back safely to NONE`() {
        val futureSeed = SpiritAppearance.PACKED_FLAG or (99 shl 4) or SpiritBody.COBALT.id
        val decoded = SpiritAppearance.fromSeed(futureSeed)
        assertEquals(SpiritBody.COBALT, decoded.body)
        assertEquals(SpiritHeadwear.NONE, decoded.headwear)
    }

    @Test
    fun `headset hides side ear studs while other headwear preserves them`() {
        assertTrue(SpiritHeadwear.HEADSET.hidesSideEarStuds)
        for (hw in SpiritHeadwear.entries) {
            if (hw != SpiritHeadwear.HEADSET) {
                assertEquals(false, hw.hidesSideEarStuds)
            }
        }
    }
}
